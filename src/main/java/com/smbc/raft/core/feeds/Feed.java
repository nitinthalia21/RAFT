package com.smbc.raft.core.feeds;

/**
 * Represents an inbound/outbound data feed used to bulk-load or verify test data.
 */
public class Feed {

    private String name;
    private String filePath;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }
}
