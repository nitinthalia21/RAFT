package com.smbc.raft.core.data.tracker;

import io.cucumber.datatable.DataTable;

import java.io.IOException;

public class SQLDataExtractor implements DataExtractor {
    private final String query;

    SQLDataExtractor(String query) {
        this.query = query;
    }

    @Override
    public DataTable getData() throws IOException {
        // Execute SQL query here
        // Return the result as a string
        return null; // Placeholder, actual implementation required
    }
}
