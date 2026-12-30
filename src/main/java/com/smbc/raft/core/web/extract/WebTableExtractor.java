package com.smbc.raft.core.web.extract;

import com.smbc.raft.core.data.tracker.DataExtractor;
import com.smbc.raft.core.web.WebTable;
import io.cucumber.datatable.DataTable;

import java.io.IOException;

/**
 * Extracts a WebTable from a given table element on the current page.
 */
public class WebTableExtractor implements DataExtractor {

    WebTable webTable;

    public WebTableExtractor(WebTable webTable)
    {
        this.webTable = webTable;
    }

    @Override
    public DataTable getData() throws IOException {
        return webTable.fetchContent();
    }
}
