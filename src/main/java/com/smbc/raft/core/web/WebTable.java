package com.smbc.raft.core.web;

import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import com.smbc.raft.core.session.SessionDataManager;
import com.smbc.raft.core.data.tracker.DataTableEnrichSaveAs;
import com.smbc.raft.steps.Hooks;

import java.util.*;

import static org.testng.Assert.fail;

public class WebTable {

    private final Page page;
    private String querySelector = null;
    private String headerSelector = null;
    private String emptyDataLocator = null;
    private List<String> headersToDiscard = new ArrayList<>();
    private LinkedHashMap<String, Integer> headers = new LinkedHashMap<>();
    private List<String> fieldNames = new ArrayList<>();

    private DataTable expectedOutput;
    private List<Map<String, String>> expectedOutputAsMaps;
    private List<String> listToMatch = null;

    private HashMap<String, Integer> columnsToMatch = null;
    private Integer HeaderIDToMatch = null;
    private Boolean headerIsPresent = false;

    private String[] cellValuesToDiscard = null;

    private static final DataTableTypeRegistry registry = new DataTableTypeRegistry(Locale.ENGLISH);
    private static final DataTable.TableConverter tableConverter = new DataTableTypeRegistryTableConverter(registry);

    public WebTable() { page = (Page) SessionDataManager.getInstance().getSessionData("Website"); }

    public void querySelector(String querySelector) { this.querySelector = querySelector; }

    public void headerSelector(String headerSelector) { this.headerSelector = headerSelector; }

    public void setExpectedOutput(DataTable expectedOutput, Boolean headerIsPresent) {
        this.expectedOutput = expectedOutput;
        this.headerIsPresent = headerIsPresent;
        this.expectedOutputAsMaps = expectedOutput.asMaps();
    }

    public void setEmptyDataLocator(String emptyDataLocator) { this.emptyDataLocator = emptyDataLocator; }

    // It defines list of headers which needs to be defined explicitly
    // It should contain the relative integer location of the column.
    public void setHeaders(LinkedHashMap<String, Integer> headers) {
        if (!this.headers.isEmpty()) {
            this.headers.clear();
        }
        this.headers = headers;
        headerIsPresent = false;
    }

    public void setFilter(String filterKey, Integer headerIDtoMatch) {
        HeaderIDToMatch = headers.get(filterKey);
        listToMatch = expectedOutput.column(headerIDtoMatch);
    }

    public void setFilters(HashMap filters) { columnsToMatch = filters; }

    // It defines list of row keys
    public void setFieldNames(String[] fieldNames) {
        // Create mutable list of strings (immutability errors with clearing method)
        this.fieldNames = new ArrayList<>(Arrays.asList(fieldNames));
    }

    public void clearFieldNames() { this.fieldNames.clear(); }

    // It defines list of headers which would be discarded from the report.
    // These columns typically contain values which is not required for testing
    // For example : Insert Date, Posting ID etc.
    public void headersToDiscard(List<String> headersToDiscard) { this.headersToDiscard = headersToDiscard; }

    public void cellValuesToDiscard(String[] cellValuesToDiscard) { this.cellValuesToDiscard = cellValuesToDiscard; }

    // Identify header names and their relative position on the screen
    private void fetchHeaderSequence(List<String> suppliedHeaders) {
        if (!this.headers.isEmpty()) {
            this.headers.clear();
        }

        if (suppliedHeaders.get(0).startsWith("?")) {
            this.headers = getAllHeadersSequence();
        } else {
            Map<String, Integer> allHeaderSequence = getAllHeadersSequence();
            if (!allHeaderSequence.isEmpty()) {
                for (String header : suppliedHeaders) {
                    this.headers.put(header, allHeaderSequence.get(header));
                }
            }
        }
    }

    private ElementHandle getTableElement() {
        page.locator(this.querySelector).isVisible();
        page.locator(this.querySelector).focus();
        return page.querySelector(this.querySelector);
    }

    // Fetch all headers
    private LinkedHashMap<String, Integer> getAllHeadersSequence() {
        LinkedHashMap<String, Integer> allHeadersSequence = new LinkedHashMap<>();
        if (this.headerSelector == null) {
            Hooks.getScenario().log("Header not present, continuing...");
            return allHeadersSequence;
        }
        try {
            page.waitForSelector(this.headerSelector);
        } catch (com.microsoft.playwright.TimeoutError err) {
            Hooks.getScenario().log("Header not present, continuing...");
            return allHeadersSequence;
        }
        // Find the table element
        List<ElementHandle> headers = page.querySelector(this.headerSelector).querySelectorAll("th");

        for (int headerNum = 0; headerNum < headers.size(); headerNum++) {
            String headerName = "";
            // TODO - This need to tidy up as it is specific to BBC table checks
            if (headers.get(headerNum).querySelectorAll("abbr").size() > 0) {
                headerName = headers.get(headerNum).querySelector("abbr").getAttribute("title");
            } else {
                headerName = headers.get(headerNum).textContent();
            }
            if (!(headerName.isEmpty() || (headersToDiscard.contains(headerName)))) {
                allHeadersSequence.put(headerName, headerNum);
            }
        }
        return allHeadersSequence;
    }

    public DataTable fetchContent() {
        List<List<String>> actualOutput = new ArrayList<>();
        Boolean includeAllRows = false;

        // if there is no data on the page yet, do not read the headers
        if (emptyDataLocator != null && page.isVisible(emptyDataLocator)) {
            return DataTable.emptyDataTable();
        }
        if (headerIsPresent || headerSelector != null) {
            fetchHeaderSequence(expectedOutput.row(0));
            if (this.headers.isEmpty()) {
                return DataTable.emptyDataTable();
            }
            List<String> columns = new ArrayList<>();
            columns.addAll(this.headers.keySet());
            actualOutput.add(columns);
        }

        if ((HeaderIDToMatch == null) || (expectedOutput.row(0).get(0).equals("?"))) {
            includeAllRows = true;
        }

        // Locate the table element
        ElementHandle tableElement = getTableElement();
        // Extract data from the table
        if (tableElement != null) {
            // Get all rows
            List<ElementHandle> rows = tableElement.querySelectorAll("tr");
            for (ElementHandle row : rows) {
                List<String> rowData = new ArrayList<>();
                // Get all cells in each row
                List<ElementHandle> cells = row.querySelectorAll("td");

                if (cells.size() >= headers.size()) {
                    if (includeAllRows || (listToMatch.contains(cells.get(HeaderIDToMatch).innerText()))) {
                        // Fetch all values on the header columns, if key headers is empty
                        for (Map.Entry<String, Integer> entry : this.headers.entrySet()) {
                            if (cells.size() > entry.getValue()) {
                                String headerValue = cells.get(entry.getValue()).textContent().trim();
                                if (cellValuesToDiscard != null) {
                                    for (String ignoreValue : cellValuesToDiscard) {
                                        headerValue = headerValue.replaceAll("\\n", " ");
                                        if (headerValue.contains(ignoreValue)) {
                                            headerValue = headerValue.replace(ignoreValue, " ");
                                        }
                                    }
                                }
                                rowData.add(headerValue);
                            }
                        }
                    }
                }

                if (!(String.join("", rowData).isEmpty())) {
                    if (columnsToMatch != null) {
                        boolean rowMatched = true;
                        for (var column : columnsToMatch.entrySet()) {
                            for (Map expectedOutputMap : expectedOutputAsMaps) {
                                if (!expectedOutputMap.get(column.getKey()).equals(rowData.get((column.getValue())))) {
                                    rowMatched = false;
                                } else {
                                    rowMatched = true;
                                }
                            }
                        }
                        if (rowMatched) {
                            actualOutput.add(rowData);
                        }
                    } else if (includeAllRows && !this.fieldNames.isEmpty()) {
                        String header = cells.get(0).textContent();
                        if (this.fieldNames.contains(header)) {
                            actualOutput.add(rowData);
                        }
                    } else {
                        // Only add if there is some content to add - do not add a blank row
                        actualOutput.add(rowData);
                    }
                }
            }
        }

        return DataTable.create(actualOutput, tableConverter);
    }

    public void clickMatchingRow(int columnIDtoClick) {
        boolean matchingRowClicked = false;
        int rowID = 0;
        String locatorToClick = "input";
        if (headerIsPresent) {
            rowID = 1;
        }
        if (this.headers.isEmpty()) {
            fetchHeaderSequence(expectedOutput.row(0));
        }
        List<String> rowStrings = expectedOutput.row(rowID);
        boolean isSaveOutputValues = expectedOutput.values().stream().anyMatch(value -> value.startsWith("Save as <"));
        DataTableEnrichSaveAs dataTableEnricher = new DataTableEnrichSaveAs();
        if (isSaveOutputValues) {
            dataTableEnricher.setExpectedOutputList(rowStrings);
        }
        page.locator(this.querySelector).scrollIntoViewIfNeeded();
        List<Locator> rows = page.locator(this.querySelector).locator("tr").all();

        // Extract data from the table
        for (Locator row : rows) {
            // Get all cells in each row
            List<String> cells = List.of(row.allInnerTexts().get(0).split("\t"));
            List<String> rowData = new ArrayList<>();
            if (this.headers.isEmpty()) {
                rowData = cells;
            } else {
                for (Map.Entry<String, Integer> entry : this.headers.entrySet()) {
                    String headerValue = cells.get(entry.getValue()).trim();
                    rowData.add(headerValue);
                }
            }

            if (isSaveOutputValues) {
                rowData = dataTableEnricher.enrichOutputAsList(rowData);
            }

            if (!this.headers.isEmpty()) {
                if (rowData.containsAll(rowStrings)) {
                    if (row.locator(locatorToClick).isVisible()) {
                        row.locator(locatorToClick).click();
                        matchingRowClicked = true;
                    } else {
                        row.locator("td").nth(columnIDtoClick).click();
                        matchingRowClicked = true;
                    }
                    break;
                }

            } else {
                if (rowData.containsAll(rowStrings)) { // if headers are not present, check if all expected result columns match in current row
                    if (row.locator(locatorToClick).isVisible()) {
                        row.locator(locatorToClick).click();
                        matchingRowClicked = true;
                    } else {
                        row.locator("td").nth(columnIDtoClick).click();
                        matchingRowClicked = true;
                    }
                    break;
                }

            }
        }
        if (!matchingRowClicked) {
            fail("Could not find matching row for :\n" + expectedOutput);
        }
    }

}
