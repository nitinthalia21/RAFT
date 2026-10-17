package com.smbc.raft.steps;

import com.smbc.raft.core.data.tracker.DataTableEnrichSaveAs;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DataTableEnrichSaveAsStep {

    private final DataTableEnrichSaveAs dataTableEnrichSaveAs = new com.smbc.raft.core.data.tracker.DataTableEnrichSaveAs();
    public DataTable actualTablePostEnrichment;

    private List<List<String>> resultTable;

    @Given("the expected table is :")
    public void the_expected_table(DataTable expectedOutput) {
        dataTableEnrichSaveAs.setExpectedOutput(expectedOutput);
    }

    @Given("the actual table output is :")
    public void the_actual_table(DataTable actualTable) {
        actualTablePostEnrichment = dataTableEnrichSaveAs.enrichOutput(actualTable);
    }

    @Then("I should get the result table :")
    public void i_should_get_the_result_table(DataTable expectedTable) {
        System.out.println("Expected Table: \n" + expectedTable);
        System.out.println("Actual Table: \n" + actualTablePostEnrichment);
        expectedTable.unorderedDiff(actualTablePostEnrichment);
    }

    @Then("I should store the dynamic values :")
    public void i_should_store_the_dynamic_value(DataTable expectedTable) {
        System.out.println("Expected Table: \n" + expectedTable);
        Map<String, String> saveAsVariables = dataTableEnrichSaveAs.getSaveAsVariables();
        List<List<String>> dynamicVariables = new ArrayList<>();
        ;

        for (var entry : saveAsVariables.entrySet()) {
            List<String> row;
            row = new ArrayList<>();
            row.add(entry.getKey());
            row.add(entry.getValue());
            dynamicVariables.add(row);
        }

        DataTable actualOutput = DataTable.create(dynamicVariables, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));

        System.out.println("Actual Table: \n" + actualOutput);
        expectedTable.unorderedDiff(actualOutput);
    }
}
