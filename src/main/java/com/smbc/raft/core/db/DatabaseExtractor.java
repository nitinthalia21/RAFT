package com.smbc.raft.core.db;

import com.smbc.raft.core.data.tracker.DataExtractor;
import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.DataTable;

import java.io.IOException;

public class DatabaseExtractor implements DataExtractor {
    public DatabaseExtractor(DataBaseManager dataBaseManager, String query) {
        this.dataBaseManager = dataBaseManager;
        this.query = query;
        Hooks.getScenario().log("***Running SQL Query :\n" + query);
    }

    private DataBaseManager dataBaseManager;
    private String query;

    @Override
    public DataTable getData() throws IOException {
        return dataBaseManager.queryOutput(query);
    }
}
