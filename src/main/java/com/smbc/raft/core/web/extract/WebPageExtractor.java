package com.smbc.raft.core.web.extract;

import com.microsoft.playwright.Page;
import com.smbc.raft.core.data.tracker.DataExtractor;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class WebPageExtractor implements DataExtractor {
    Page page;
    String textToCheck;
    DataTable expectedData;

    public WebPageExtractor(Page page) {
        this.page = page;
        expectedData = DataTable.emptyDataTable();
    }

    public void setTextChecker(String textToCheck) { this.textToCheck = textToCheck; }

    @Override
    public DataTable getData() throws IOException {
        String textToCheck = page.title();
        List<List<String>> expectedString = new ArrayList<>();
        expectedString.add(Arrays.asList(textToCheck));
        final DataTableTypeRegistry registry = new DataTableTypeRegistry(Locale.ENGLISH);
        final DataTable.TableConverter tableConverter = new DataTableTypeRegistryTableConverter(registry);
        return expectedData.create(expectedString, tableConverter);
    }
}
