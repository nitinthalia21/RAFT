package com.smbc.raft.core.reporting.config;

/**
 * Which HTML reports are produced (plugin option type). The Cucumber JSON file is always written,
 * so Xray publishing works with any value, NONE included.
 */
public enum ReportType {
    EXTENT,
    MASTERTHOUGHT,
    BOTH,
    NONE;

    public boolean extent() {
        return this == EXTENT || this == BOTH;
    }

    public boolean masterthought() {
        return this == MASTERTHOUGHT || this == BOTH;
    }
}
