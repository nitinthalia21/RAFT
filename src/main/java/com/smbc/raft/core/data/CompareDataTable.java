package com.smbc.raft.core.data;

import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.TableDiffException;
import org.testng.Assert;

import java.util.Collections;
import java.util.List;

public class CompareDataTable {

    public void compare(String expectedString, String actualString) {
        DataTable expectedOutput = DataTable.create(List.of(Collections.singletonList(expectedString)));
        DataTable actualOutput = DataTable.create(List.of(Collections.singletonList(actualString)));
        compare(expectedOutput, actualOutput);
    }

    public void compare(DataTable expectedOutput, DataTable actualOutput) {
        compareTable(expectedOutput, actualOutput, false);
    }

    public void compareWithOrder(DataTable expectedOutput, DataTable actualOutput) {
        compareTable(expectedOutput, actualOutput, true);
    }

    private void compareTable(DataTable expectedOutput, DataTable actualOutput, Boolean isOrdered) {
        showDetails(expectedOutput, actualOutput);
        try {
            if (isOrdered) {
                expectedOutput.diff(actualOutput);
            } else {
                expectedOutput.unorderedDiff(actualOutput);
            }

            Hooks.getScenario().log("Pass: expected and actual data are same.");
        } catch (TableDiffException ex) {
            String[] differences = ex.getMessage().split("\n");
            for (var diff : differences) {
                if (diff.strip().startsWith("+") || diff.strip().startsWith("-")) {
                    if (!diff.contains("[empty]")) {
                        Hooks.getScenario().log(ex.getMessage());
                        Assert.fail("FAIL: expected and actual data have mismatches.");
                    }
                }
            }
        }
    }

    private void showDetails(DataTable expectedOutput, DataTable actualOutput) {
        Hooks.getScenario().log("Expected Data :-\n" + expectedOutput.toString());
        Hooks.getScenario().log("Actual Data :-\n" + actualOutput.toString());
    }
}
