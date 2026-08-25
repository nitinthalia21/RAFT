package com.smbc.raft.core.data.tracker;

import io.cucumber.datatable.CucumberDataTableException;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DataTableEnrichSaveAs {
    LinkedHashMap<String, String> saveAsVariables = new LinkedHashMap<>();
    List<List<String>> expectedOutputLists;

    List<String> expectedOutputList;
    public static final String saveAsPrefix = "Save as <";

    public void setExpectedOutput(DataTable expectedOutput) {
        expectedOutputLists = expectedOutput.asLists();
    }

    public void setExpectedOutputList(List<String> expectedOutputList) {
        this.expectedOutputList = expectedOutputList;
    }

    public Map<String, String> getSaveAsVariables() {
        return saveAsVariables;
    }

    public DataTable enrichOutput(DataTable actualOutput) {
        saveAsVariables.clear();
        try {
            List<List<String>> mergedOutputLists = actualOutput.asLists();
            for (List<String> expectedRow : expectedOutputLists) {
                for (List<String> actualRow : mergedOutputLists) {
                    if (isMatch(expectedRow, actualRow)) {
                        break;
                    }
                }
            }

            return DataTable.create(mergedOutputLists, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
        } catch (CucumberDataTableException ex) {
            // if there was an exception, will just return original list
            return actualOutput;
        }
    }

    public List<String> enrichOutputAsList(List<String> actualResultList) {
        saveAsVariables.clear();
        List<String> updatedActualOutput = new ArrayList<>();
        for (int i = 0; i < expectedOutputList.size(); i++) {
            if (expectedOutputList.get(i).startsWith(saveAsPrefix)) {
                updatedActualOutput.add(expectedOutputList.get(i));
            } else {
                updatedActualOutput.add(actualResultList.get(i));
            }
        }
        return updatedActualOutput;
    }

    private boolean isMatch(List<String> expectedRow, List<String> actualRow) {
        String saveAsVariable = "";
        boolean matched = false;
        for (int j = 0; j < expectedRow.size(); j++) {
            String column = expectedRow.get(j);
            if (column.startsWith(saveAsPrefix)) {
                continue; // Skip comparison for elements starting with "Save As Variable"
            }
            if (!actualRow.get(j).equals(column)) {
                return false; // If any element does not match, return false
            }
        }

        for (int i = 0; i < actualRow.size(); i++) {
            if (expectedRow.get(i).startsWith(saveAsPrefix)) {
                saveAsVariable = StringUtils.substringBetween(expectedRow.get(i), "<", ">");
                // in case of multiple rows, if we have already modified a row with save as prefix, ignore this row
                if (!actualRow.get(i).startsWith(saveAsPrefix)) {
                    saveAsVariables.put(saveAsVariable, actualRow.get(i));
                    actualRow.set(i, expectedRow.get(i));
                    matched = true;
                }
            }
        }

        return matched;
    }
}
