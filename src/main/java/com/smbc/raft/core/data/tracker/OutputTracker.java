package com.smbc.raft.core.data.tracker;

import com.smbc.raft.core.config.ProfileConfig;
import com.smbc.raft.core.data.TestDataManager;
import com.smbc.raft.core.data.transformer.DataTransformer;
import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.TableDiffException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class OutputTracker {

    // TODO - Change this to validate any data type/object such as string or number.
    private DataTable expectedOutput;
    private final DataExtractor dataExtractor;
    private final int maxIterations;
    private final int intervalSeconds;
    private final Runnable postFunction;

    private List<String> storeColumnsAs;
    private List<String> ignoreColumns;

    private boolean matchAllRowsInResult;
    private TestDataManager testDataManager;
    private DataTransformer dataTransformer;

    OutputTracker(DataTable expectedOutput, DataExtractor dataExtractor, String retryOption, Runnable postFunction, boolean matchingOption) {
        ProfileConfig profileConfig = ProfileConfig.getInstance();
        this.expectedOutput = expectedOutput;
        this.dataExtractor = dataExtractor;
        this.maxIterations = Integer.parseInt(profileConfig.getProperty("OutputTracker." + retryOption + ".MaxIterations"));
        this.intervalSeconds = Integer.parseInt(profileConfig.getProperty("OutputTracker." + retryOption + ".IntervalSeconds"));
        this.postFunction = postFunction;
        this.testDataManager = TestDataManager.getInstance();
        this.storeColumnsAs = new ArrayList<>();
        this.ignoreColumns = new ArrayList<>();
        this.matchAllRowsInResult = matchingOption;
        this.dataTransformer = new DataTransformer();
    }

    public void storeMatchingColumns(DataTable actualOutputTable) {
        // Take a list of columns
        // extract from actual output and store in TestDataManager
        List<Map<String, String>> actualOutputAsMaps = actualOutputTable.asMaps();
        List<Map<String, String>> expOutputAsMaps = expectedOutput.asMaps();

        for (var actualOutputRow : actualOutputAsMaps) {
            for (var expectedOutputRow : expOutputAsMaps) {
                boolean rowMatched = true;
                for (var actualOutputColumn : actualOutputRow.keySet()) {
                    String actualOutputValue = actualOutputRow.get(actualOutputColumn);
                    if (!storeColumnsAs.contains(actualOutputColumn)) { //We need to use this column to match
                        if (!expectedOutputRow.values().contains(actualOutputValue)) {
                            rowMatched = false;
                        }
                    }
                }

                if (rowMatched) {
                    Hooks.getScenario().log("Storing Test Data variables as below : ");
                    for (var columnToStore : storeColumnsAs) {
                        storeReferenceData(columnToStore, expectedOutputRow, actualOutputRow);
                    }
                    break;
                }
            }
        }
    }

    private void storeReferenceData(String columnName, Map<String, String> expectedResult, Map<String, String> actualResult) {
        if (!ignoreColumns.contains(columnName)) {
            String refPlaceHolder = expectedResult.get(columnName);
            if (refPlaceHolder != null) {
                String resolvedRef = actualResult.get(columnName);
                if (!refPlaceHolder.equals(resolvedRef)) { // This means both values are different and needs storing
                    Hooks.getScenario().log(refPlaceHolder + " = " + resolvedRef);
                    testDataManager.addTestData(refPlaceHolder, resolvedRef);
                }
            }
        }
    }

    public String checkOutput() throws InterruptedException, IOException {
        int currentIteration = 1;

        boolean isSaveOutputValues = expectedOutput.values().stream().anyMatch(value -> value.startsWith(DataTableEnrichSaveAs.saveAsPrefix));
        DataTableEnrichSaveAs dataTableEnricher = new DataTableEnrichSaveAs();
        if (isSaveOutputValues) {
            dataTableEnricher.setExpectedOutput(expectedOutput);
        }

        DataTable expectedTableWithVariables = dataTransformer.reverseNormalizeTestData(expectedOutput);

        while (currentIteration <= maxIterations) {
            Hooks.getScenario().log("\n ** Attempt " + currentIteration + " of " + maxIterations);
            // Pull data
            DataTable actualOutput = dataExtractor.getData();

            boolean matched = true;

            try {
                if (isSaveOutputValues) {
                    if (actualOutput.height() <= 1 && actualOutput.values().size() > 2) { // actualOutput.values
                        Hooks.getScenario().log("No output data found.");
                        expectedTableWithVariables.unorderedDiff(actualOutput);
                    } else {
                        Hooks.getScenario().log("Actual Output with values \n" + actualOutput);
                        DataTable actualModifiedOutput = dataTableEnricher.enrichOutput(actualOutput);
                        DataTable actualOutputWithVariableNames = dataTransformer.reverseNormalizeTestData(actualModifiedOutput);
                        Hooks.getScenario().log("Actual Output with keys \n" + actualOutputWithVariableNames);
                        expectedTableWithVariables.unorderedDiff(actualOutputWithVariableNames);
                    }

                    List<List<String>> mappedVariables = new ArrayList<>();
                    mappedVariables.add(List.of("Key", "Value"));
                    for (var entry : dataTableEnricher.getSaveAsVariables().entrySet()) {
                        mappedVariables.add(List.of(entry.getKey(), entry.getValue()));
                        testDataManager.addTestData(entry.getKey(), entry.getValue());
                    }
                    System.out.println("Data Matched. \nGoing to save additional key value mapping:-\n" + DataTable.create(mappedVariables));
                } else {
                    Hooks.getScenario().log("Actual Output with values \n" + actualOutput);
                    DataTable actualOutputWithVariableNames = dataTransformer.reverseNormalizeTestData(actualOutput);
                    Hooks.getScenario().log("Actual Output with keys \n" + actualOutputWithVariableNames);
                    expectedTableWithVariables.unorderedDiff(actualOutputWithVariableNames);
                }
            } catch (TableDiffException e) {
                String[] differences = e.getMessage().split("\n");
                for (var diff : differences) {
                    if (!matchAllRowsInResult) {
                        if (diff.startsWith("tables were different:")) { // continue for first line of difference
                        } else if (diff.strip().startsWith("-")) {
                            if (!diff.contains("[empty]")) {
                                matched = false;
                            }
                        }
                    } else if (diff.strip().startsWith("+") || diff.strip().startsWith("-")) {
                        if (!diff.contains("[empty]")) {
                            matched = false;
                        }
                    }
                }

                if (currentIteration == maxIterations) {
                    Hooks.getScenario().log(e.getMessage());
                }
            }

            // Check if the extracted data matches the expected output
            if (matched) {
                Hooks.getScenario().log("Output matched!");
                if (storeColumnsAs.size() > 0) {
                    // Handle matching of handleMatch(actOutput, expOutput)
                    storeMatchingColumns(actualOutput);
                }

                return "Output matched!";
            } else if (postFunction != null && currentIteration < maxIterations) {
                // Execute post-function
                postFunction.run();
            }

            // Sleep for specified interval
            Hooks.getScenario().log("\n Data not matched. Going to retry after " + intervalSeconds + " seconds");
            TimeUnit.SECONDS.sleep(intervalSeconds);
            currentIteration++;
        }
        // TODO - Raise failure if the output doesn't match
        return "Output not found within specified iterations!";
    }
}
