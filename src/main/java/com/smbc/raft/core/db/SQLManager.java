package com.smbc.raft.core.db;


import com.google.common.io.Files;
import io.cucumber.datatable.DataTable;
import org.apache.commons.io.Charsets;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class SQLManager {

    String sqlQuery;

    public void setSQLQuery(String sqlQuery) { this.sqlQuery = sqlQuery; }

    public String getSQLQuery() { return sqlQuery; }

    public void setSQLFile(String sqlQueryFilePath) {
        File file = new File(sqlQueryFilePath);
        try {
            this.sqlQuery = Files.toString(file, Charsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void applyFilter(DataTable filterCriteria) {
        int start_idx = sqlQuery.indexOf("--FILTER_CRITERIA");
        int end_idx = sqlQuery.indexOf("}", start_idx + 1);
        while (!(start_idx < 0)) {
            String partQuery = sqlQuery.substring(start_idx, end_idx);
            String newQuerySegment = prepareAdditionalParamsForQuery(partQuery, filterCriteria);
            sqlQuery = sqlQuery.replace(sqlQuery.substring(start_idx, end_idx + 1), newQuerySegment);
            start_idx = sqlQuery.indexOf("--FILTER_CRITERIA", start_idx + 1);
            end_idx = sqlQuery.indexOf("}", end_idx + 1);
        }
    }

    public void applySelectColumn(List<String> params) {
        int select_idx = sqlQuery.indexOf("SELECT");
        int from_idx = sqlQuery.indexOf("FROM");
        while (!(select_idx < 0)) {
            String partQuery = sqlQuery.substring(select_idx, from_idx);
            String newQuerySegment = prepareSelectPartOfTheQuery(partQuery, DataTable.create(Arrays.asList(params)));
            sqlQuery = sqlQuery.replace(partQuery, newQuerySegment);
            select_idx = sqlQuery.indexOf("SELECT", select_idx + 1);
            from_idx = sqlQuery.indexOf("FROM", from_idx + 1);
        }
    }

    public String prepareQuery(String query, DataTable params) {
        int select_idx = query.indexOf("SELECT");
        int from_idx = query.indexOf("FROM");
        while (!(select_idx < 0)) {
            String partQuery = query.substring(select_idx, from_idx);
            String newQuerySegment = prepareSelectPartOfTheQuery(partQuery, params);
            query = query.replace(partQuery, newQuerySegment);
            select_idx = query.indexOf("SELECT", select_idx + 1);
            from_idx = query.indexOf("FROM", from_idx + 1);
        }
        int start_idx = query.indexOf("--FILTER_CRITERIA");
        int end_idx = query.indexOf("}", start_idx + 1);
        while (!(start_idx < 0)) {
            String partQuery = query.substring(start_idx, end_idx);
            String newQuerySegment = prepareAdditionalParamsForQuery(partQuery, params);
            query = query.replace(query.substring(start_idx, end_idx + 1), newQuerySegment);
            start_idx = query.indexOf("--FILTER_CRITERIA", start_idx + 1);
            end_idx = query.indexOf("}", end_idx + 1);
        }
        return query;
    }

    private String prepareAdditionalParamsForQuery(String partQuery, DataTable paramsTable) {
        String additionalConditionsStr;
        List<Map<String, String>> params = paramsTable.asMaps();
        ArrayList<String> additionalConditionsArr = new ArrayList<>();
        Map columns = params.get(0);
        LinkedHashMap<String, List> colum_details = new LinkedHashMap<>();
        for (var column_key : columns.keySet()) {
            Pattern equalsPattern = Pattern.compile(".+" + column_key + "=.+");
            Pattern likePattern = Pattern.compile(".+" + column_key + "LIKE.+");
            Matcher eqMatcher = equalsPattern.matcher(partQuery);
            Matcher likeMatcher = likePattern.matcher(partQuery);
            if (eqMatcher.find()) {
                String select_clause = eqMatcher.group();
                String[] select_clauses = select_clause.split("=");
                colum_details.put(select_clauses[0].trim(), List.of(select_clauses[1].trim(), "="));
            } else if (likeMatcher.find()) {
                String select_clause = likeMatcher.group();
                String[] select_clauses = select_clause.split("LIKE");
                colum_details.put(select_clauses[0].trim(), List.of(select_clauses[1].trim(), "LIKE"));
            }
        }
        // Now lets construct our additional params part
        for (var eachRow : params) {
            String newAddParams = null;
            for (var eachColumn : eachRow.entrySet()) {
                String columnName = eachColumn.getKey();
                String columnValue = eachColumn.getValue();
                if (colum_details.get(columnName) != null) {
                    if (newAddParams == null) {
                        if (colum_details.get(columnName).get(1) == "=") {
                            newAddParams = colum_details.get(columnName).get(0) + "='" + columnValue + "'";
                        } else if (colum_details.get(columnName).get(1) == "LIKE") {
                            newAddParams = colum_details.get(columnName).get(0) + " LIKE '%" + columnValue + "%'";
                        }
                    } else {
                        if (colum_details.get(columnName).get(1) == "=") {
                            newAddParams = newAddParams + " AND " + colum_details.get(columnName).get(0) + "='" + columnValue + "'";
                        } else if (colum_details.get(columnName).get(1) == "LIKE") {
                            newAddParams = newAddParams + " AND " + colum_details.get(columnName).get(0) + " LIKE '%" + columnValue + "%'";
                        }
                    }
                }
            }
            if (newAddParams != null) {
                additionalConditionsArr.add(newAddParams);
            }
        }
        additionalConditionsStr = "AND\n";
        if (additionalConditionsArr.size() > 0) {
            for (var condition : additionalConditionsArr) {
                if (!additionalConditionsStr.contains(condition)) {
                    additionalConditionsStr = additionalConditionsStr + "(\n\t(" + condition + ")\n)";
                }
            }
        }
        return additionalConditionsStr.replace(")(", "OR\t");
    }

    //Builds a SQL query string based on the provided list of column headers
    private String prepareSelectPartOfTheQuery(String SQL_TEMPLATE, DataTable expectedOutput) {
        LinkedHashMap<String, String> column_details = new LinkedHashMap<>();
        StringBuilder queryBuilder = new StringBuilder("SELECT\n");
        boolean firstColumn = true;
        List<String> headers = expectedOutput.row(0);
        // Iterate over each header to find and append the corresponding column from the template
        for (String column : headers ) {
            int startIndex = SQL_TEMPLATE.indexOf("\"" + column + "\"");
            if (startIndex != -1) {
                int endIndex = SQL_TEMPLATE.indexOf("\n", startIndex);
                if (firstColumn) {
                    queryBuilder.append("    ");
                    firstColumn = false;
                } else {
                    queryBuilder.append("   ,");
                }
                queryBuilder.append(SQL_TEMPLATE, startIndex, endIndex + 1);
            }
        }
        return queryBuilder.toString();
    }

    public String prepareQueryFromFile(String filePath, DataTable params) {
        ClassLoader classloader = Thread.currentThread().getContextClassLoader();
        InputStream is = classloader.getResourceAsStream(filePath);
        // Check if template file was found & throw error
        if (is == null) try {
            throw new FileNotFoundException("Could not locate file : " + filePath);
        } catch (FileNotFoundException e) {
            throw new RuntimeException(e);
        }
        String rawQuery = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8)).lines().collect(Collectors.joining("\n"));
        return prepareQuery(rawQuery, params);
    }
}
