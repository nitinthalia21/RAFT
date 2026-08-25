package com.smbc.raft.core.data.tracker;

import io.cucumber.datatable.DataTable;

/**
 * Builder for configuring the output tracker
 */
public class OutputTrackerBuilder {
    private DataTable expectedOutput;
    private DataExtractor dataExtractor;
    private String retryOption = "Once";
    private Runnable postFunction;

    private boolean matchAllRowsInResult = true;

    public OutputTrackerBuilder withExpectedOutput(DataTable expectedOutput) {
        this.expectedOutput = expectedOutput;
        return this;
    }

    public OutputTrackerBuilder withDataExtractor(DataExtractor dataExtractor) {
        this.dataExtractor = dataExtractor;
        return this;
    }

    public OutputTrackerBuilder withMatchingAllRows(boolean match) {
        this.matchAllRowsInResult = match;
        return this;
    }

    public OutputTrackerBuilder withRetryOption(String retryOption) {
        this.retryOption = retryOption;
        return this;
    }

    public OutputTrackerBuilder withPostFunction(Runnable postFunction) {
        this.postFunction = postFunction;
        return this;
    }

    public OutputTracker track() {
        return new OutputTracker(expectedOutput, dataExtractor, retryOption, postFunction, matchAllRowsInResult);
    }
}
