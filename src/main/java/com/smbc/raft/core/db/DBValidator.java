package com.smbc.raft.core.db;

import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.tracker.DataExtractor;
import com.smbc.raft.core.data.tracker.OutputTracker;
import com.smbc.raft.core.data.tracker.OutputTrackerBuilder;
import com.smbc.raft.core.data.transformer.DataTransformer;
import io.cucumber.datatable.DataTable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.testng.AssertJUnit.fail;

public class DBValidator {
    private List<String> ignoreColumns;
    private String sqlString;
    private String sqlFilePath;
    private String database;

    private DataTransformer dataTransformer;
    private SQLManager sqlManager;
    private DataBaseManager dataBaseManager;

    public void setIgnoreColumn(String ignoreColumn) { ignoreColumns.add(ignoreColumn); }

    public void setSqlString(String sqlString) { this.sqlString = sqlString; }

    public void setSqlFilePath(String sqlFilePath) { this.sqlFilePath = sqlFilePath; }

    public void setDatabase(String db) {
        this.database = db;
        dataBaseManager = DataBaseManager.connect(this.database);
    }

    public DBValidator() {
        ignoreColumns = new ArrayList<>();
        dataTransformer = new DataTransformer();
        sqlManager = new SQLManager();
    }

    public void validateResults(DataTable expectedOutput) {
        dataTransformer.setExpectedOutput(expectedOutput);
        expectedOutput = (DataTable) dataTransformer.normalizeData();
        String query = "";
        if (sqlFilePath != null) {
            query = sqlManager.prepareQueryFromFile(sqlFilePath, expectedOutput);
        } else {
            query = sqlManager.prepareQuery(sqlString, expectedOutput);
        }
        OutputTrackerBuilder builder = new OutputTrackerBuilder();

        DataExtractor dataExtractor = new DatabaseExtractor(dataBaseManager, query);

        // Build the output checker with a post-function
        OutputTracker outputChecker = builder
                .withExpectedOutput(expectedOutput)
                .withRetryOption("Long")
                .withDataExtractor(dataExtractor)
                .track();

        // Check the output
        try {
            String result = outputChecker.checkOutput();
            if (!result.equals("Output matched!")) {
                fail("Expected output did not match with actual output..");
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
