package com.smbc.raft.core.data.transformer;

import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.TestDataManager;
import com.smbc.raft.core.date.DateManager;
import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.CucumberDataTableException;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DataTransformer<T> {

    private T object;
    private DateManager dateManager;
    private TestDataManager testDataManager;
    private RunConfig runConfig;
    Pattern testDataPattern;
    Pattern configDataPattern;
    String startToken = "<";
    String endToken = ">";
    private HashMap<String, String> dataMapping = new HashMap<>();

    public DataTransformer() {
        this.dateManager = new DateManager();
        this.testDataManager = TestDataManager.getInstance();
        this.runConfig = RunConfig.getInstance();
        this.testDataPattern = Pattern.compile("(" + startToken + ".*?" + endToken + ")");
    }

    public void setExpectedOutput(T object) {
        Hooks.getScenario().log("\nExpected output is as below :- : \n" + object);
        this.object = object;
    }

    public void setDataMappingValues(String originalValue, String mappedValue) {
        dataMapping.put(originalValue, mappedValue);
    }

    public void setDateProfile(String dateProfile) {
        this.dateManager.setDateProfile(dateProfile);
    }

    public T normalizeData() {
        if (object instanceof DataTable) {
            return (T) normalizeDataTable((DataTable) object);
        } else if (object instanceof String) {
            return (T) normalizeString((String) object);
        } else {
            throw new UnsupportedOperationException("Unsupported data type: " + object.getClass());
        }
    }

    private DataTable normalizeDataTable(DataTable testDataTable) {
        List<List<String>> testDataTableRows = testDataTable.asLists();
        List<List<String>> updatedTestDataTableRows = new ArrayList<>();
        for (List<String> testDataTableRow : testDataTableRows) {
            List<String> updatedTestDataTableRow = new ArrayList<>();
            for (String column : testDataTableRow) {
                String originalValue = column;
                column = normalizeString(column);
                updatedTestDataTableRow.add(column);
                if (originalValue != null) {
                    // Add the mapped column when we want to replace the actual values with variables
                    if (!originalValue.equals(column)) {
                        testDataManager.addExternalTestData(originalValue, column);
                    }
                }
            }
            updatedTestDataTableRows.add(updatedTestDataTableRow);
        }
        return DataTable.create(updatedTestDataTableRows, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
    }

    private String normalizeString(String column) {
        // Now if data mapper is available lets replace it in the expected result
        if (column != null && !dataMapping.isEmpty()) {
            for (var entry : dataMapping.entrySet()) {
                String k = String.valueOf(entry.getKey());
                String v = String.valueOf(entry.getValue());
                column = column.replaceAll(Pattern.quote(k), Matcher.quoteReplacement(v));
            }
        }
        if (column == null) {
            column = "";  // replace null with blanks
        } else if (column.startsWith("<?xml")) {
            return column;
        } else if (column.startsWith("TODAY")) { // Handle dates column
            column = dateManager.calculateDate(column);
        } else if (column.startsWith(startToken + "$Env.") && column.endsWith(endToken)) { // Handle test data which reference run config
            column = column.replace(startToken + "$Env.", "");
            column = column.replace(endToken, "");
            column = runConfig.getProperty(column);
        } else if (column.startsWith(startToken) && column.endsWith(endToken)) { // Handle test data
            column = updateValueFromTestData(column);
        } else if (column.startsWith("Save as") && column.endsWith(endToken)) { // Handle test data which needs saving
            // Nothing to do here...
        } else if (column.contains(startToken) && column.contains(endToken)) { // Handle test data which is embedded within other text
            column = updateEmbeddedToken(column);
        }
        return column;
    }

    private String updateEmbeddedToken(String column) {
        String embeddedTokenName = null;
        String embeddedTokenValue = null;
        Matcher matcher = this.testDataPattern.matcher(column);
        while (matcher.find()) {
            embeddedTokenName = matcher.group(1);
            if (column.contains("#" + embeddedTokenName)) { // There could be cases we do not want to update further
                column = column.replaceFirst("#" + embeddedTokenName, embeddedTokenName);
            } else if (embeddedTokenName.startsWith(startToken + "$Env.")) {
                String runConfigToken = embeddedTokenName;
                runConfigToken = runConfigToken.replace(startToken + "$Env.", "");
                runConfigToken = runConfigToken.replace(endToken, "");
                embeddedTokenValue = runConfig.getProperty(runConfigToken);
                column = column.replace(embeddedTokenName, embeddedTokenValue);
            } else {
                embeddedTokenValue = updateValueFromTestData(embeddedTokenName);
                column = column.replace(embeddedTokenName, embeddedTokenValue);
                testDataManager.addExternalTestData(embeddedTokenName, embeddedTokenValue);
            }
        }
        return column;
    }

    public DataTable reverseNormalizeTestData(DataTable testDataTable) {
        /**
         * This function will remove actual values from a table and will replace with original tokens
         */
        TestDataManager testDataManager = TestDataManager.getInstance();
        Map expDataMapping = testDataManager.getExternalTestData();
        try {
            List<List<String>> testDataTableRows = testDataTable.asLists();
            List<List<String>> updatedTestDataTableRows = new ArrayList<>();
            for (List<String> testDataTableRow : testDataTableRows) {
                List<String> updatedTestDataTableRow = new ArrayList<>();
                for (String column : testDataTableRow) {
                    if (column == null) { // Nothing to do if column is null
                    } else if (expDataMapping.values().contains(column)) {
                        for (var pair : expDataMapping.keySet()) {
                            if (column.equals(expDataMapping.get(pair))) {
                                column = startToken + (String) pair + endToken;
                            } else if (column.contains((CharSequence) expDataMapping.get(pair))) {
                                column = column.replace((CharSequence) expDataMapping.get(pair), startToken + (String) pair + endToken);
                            }
                        }
                    }
                    updatedTestDataTableRow.add(column);
                }
                updatedTestDataTableRows.add(updatedTestDataTableRow);
            }
            return DataTable.create(updatedTestDataTableRows, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
        } catch (CucumberDataTableException ex) {
            return testDataTable;
        }
    }

    private String updateValueFromTestData(String origValue) {
        String removedTokens = origValue.replace(startToken, "");
        removedTokens = removedTokens.replace(endToken, "");
        TestDataManager testDataManager = TestDataManager.getInstance();
        return testDataManager.getTestData(removedTokens);
    }
}
