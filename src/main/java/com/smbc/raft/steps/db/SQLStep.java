package com.smbc.raft.steps.db;

import com.smbc.raft.core.data.CompareDataTable;
import com.smbc.raft.core.data.transformer.DataTransformer;
import com.smbc.raft.core.db.DBValidator;
import com.smbc.raft.core.db.DataBaseManager;
import com.smbc.raft.core.db.SQLManager;
import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;

import java.nio.file.Path;

public class SQLStep {
    SQLManager sqlManager;
    String databaseType = null;

    // TODO - Make a generic step with configuration at the test framework level

    @Given("I check trade details for the following trades in the GIN database")
    public void runQueryGINTrade(DataTable filterCriteria) {
        DataTransformer dataTransformer = new DataTransformer();
        dataTransformer.setExpectedOutput(filterCriteria);
        filterCriteria = (DataTable) dataTransformer.normalizeData();
        createDynamicQuery("resources/sql/GIN/trade_details.sql", filterCriteria);
    }


    @Given("I check details for the following securities in the GIN database")
    public void runQueryGINSecurity(DataTable filterCriteria) {
        createDynamicQuery("resources/sql/GIN/instrument_details.sql", filterCriteria);
    }


    @Given("I run the {string} query in the {string} database with the following parameters")
    public void runQuery(String sqlFile, String databaseType, DataTable sqlParams) {
        sqlParams = transformDataTable(sqlParams);
        runQueryUsingParams(queryFunctionSQLFile(sqlFile, databaseType), databaseType, sqlParams);
    }


    @Given("I check the following {string} in the {string} database")
    public void dbQuery(String queryFunction, String databaseType, DataTable filterCriteria) {
        createDynamicQuery(queryFunctionSQLFile(queryFunction, databaseType), filterCriteria);
        this.databaseType = databaseType;
    }


    @Then("the following output must be present")
    public void sqlOutputCheck(DataTable expectedOutput) {
        if (!(expectedOutput.row(0).get(0).equals("?"))) {
            sqlManager.applySelectColumn(expectedOutput.row(0));
        }
        verifySQLOutput(this.databaseType, sqlManager.getSQLQuery(), expectedOutput);
    }


    private void createDynamicQuery(String sqlQueryFile, DataTable filterCriteria) {
        filterCriteria = transformDataTable(filterCriteria);
        sqlManager = new SQLManager();
        sqlManager.setSQLFile(sqlQueryFile);
        sqlManager.applyFilter(filterCriteria);
        sqlManager.applySelectColumn(filterCriteria.row(0));
        Hooks.getScenario().log(sqlManager.getSQLQuery());
    }

    private void runQueryUsingParams(String sqlQueryFile, String dbType, DataTable queryParams) {
        sqlManager = new SQLManager();
        sqlManager.setSQLFile(sqlQueryFile);
        DataBaseManager dbMgr = DataBaseManager.connect(dbType);

        String sqlQueryString = sqlManager.getSQLQuery();
        for (var feedDetail : queryParams.asMaps()) {
            String outputSQLQuery = sqlQueryString;
            for (var key : feedDetail.keySet()) {
                outputSQLQuery = outputSQLQuery.replaceAll("\\{" + key + "\\}", feedDetail.get(key));
            }
            Hooks.getScenario().log(outputSQLQuery);
            dbMgr.runQuery(outputSQLQuery);
        }
    }

    @Then("the following output should be populated for the {string}")
    public void checkSQLOutput(String typeOfOutput, DataTable expectedOutput) {
        expectedOutput = transformDataTable(expectedOutput);
        Hooks.getScenario().log("Fetching " + typeOfOutput + " from database");
        if (!(expectedOutput.row(0).get(0).equals("?"))) {
            sqlManager.applySelectColumn(expectedOutput.row(0));
        }

        Hooks.getScenario().log(sqlManager.getSQLQuery());
        verifySQLOutput("GIN", sqlManager.getSQLQuery(), expectedOutput);
    }

    private static DataTable transformDataTable(DataTable expectedOutput) {
        DataTransformer dataTransformer = new DataTransformer();
        dataTransformer.setExpectedOutput(expectedOutput);
        expectedOutput = (DataTable) dataTransformer.normalizeData();
        return expectedOutput;
    }

    @Given("the following {string} exists in the {string} database")
    @Then("verify the following {string} in the {string} database")
    public void verifyData(String queryFunction, String databaseType, DataTable expectedOutput) {
        expectedOutput = transformDataTable(expectedOutput);
        String sqlQueryFile = queryFunctionSQLFile(queryFunction, databaseType);
        createDynamicQuery(sqlQueryFile, expectedOutput);
        verifySQLOutput(databaseType, sqlManager.getSQLQuery(), expectedOutput);
    }

    private String queryFunctionSQLFile(String queryFunction, String databaseType) {
        return "resources/sql/" + databaseType + "/" + queryFunction.replaceAll(" ", "_").toLowerCase() + ".sql";
    }

    private void verifySQLOutput(String dbType, String sqlQuery, DataTable expectedOutput) {
        DataBaseManager dbMgr = DataBaseManager.connect(dbType);
        DataTable actualOutput = dbMgr.queryOutput(sqlQuery);
        Hooks.getScenario().log(sqlQuery);
        CompareDataTable compareDataTable = new CompareDataTable();
        compareDataTable.compare(expectedOutput, actualOutput);
    }

    @Then("wait for the following {string} in the {string} database")
    public void waitQueryDatabase(String queryFunction, String databaseType, DataTable expectedData) {
        DBValidator dbValidator;
        dbValidator = new DBValidator();

        DataTransformer dataTransformer = new DataTransformer();
        dataTransformer.setExpectedOutput(expectedData);
        expectedData = (DataTable) dataTransformer.normalizeData();

        dbValidator.setDatabase(databaseType);
        createDynamicQuery(queryFunctionSQLFile(queryFunction, databaseType), expectedData);
        dbValidator.setSqlString(sqlManager.getSQLQuery());
        dbValidator.validateResults(expectedData);
    }
}
