package com.smbc.raft.core.data.tracker;

import io.cucumber.datatable.DataTable;

import java.io.IOException;

public interface DataExtractor {
    DataTable getData() throws IOException;
}
