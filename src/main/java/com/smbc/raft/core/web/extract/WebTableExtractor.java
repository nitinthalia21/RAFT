package com.smbc.raft.core.web.extract;

import com.smbc.raft.core.web.WebTable;

/**
 * Extracts a WebTable from a given table element on the current page.
 */
public class WebTableExtractor {

    public WebTable extract(String tableLocator) {
        // TODO: locate table element and parse rows/cells
        return new WebTable();
    }
}
