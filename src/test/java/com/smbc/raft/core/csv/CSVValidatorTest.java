package com.smbc.raft.core.csv;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class CSVValidatorTest {

    private static void assertRejected(String message, Runnable call) {
        CSVException e = assertThrows(CSVException.class, call::run);
        assertEquals(message, e.getMessage());
    }

    // ================================================================== validateFilePath

    @Test
    public void filePathAcceptsNormalPath() {
        CSVValidator.validateFilePath("data/trades.csv");
        CSVValidator.validateFilePath(" padded.csv ");
    }

    @Test
    public void filePathRejectsNullEmptyAndBlank() {
        String message = "CSV file path cannot be null or empty";
        assertRejected(message, () -> CSVValidator.validateFilePath(null));
        assertRejected(message, () -> CSVValidator.validateFilePath(""));
        assertRejected(message, () -> CSVValidator.validateFilePath("   "));
        assertRejected(message, () -> CSVValidator.validateFilePath("\t\r\n"));
    }

    // ================================================================== validateColumnName

    @Test
    public void columnNameAcceptsNormalName() {
        CSVValidator.validateColumnName("TradeId");
        CSVValidator.validateColumnName("Trade Id");
    }

    @Test
    public void columnNameRejectsNullEmptyAndBlank() {
        String message = "Column name cannot be null or empty";
        assertRejected(message, () -> CSVValidator.validateColumnName(null));
        assertRejected(message, () -> CSVValidator.validateColumnName(""));
        assertRejected(message, () -> CSVValidator.validateColumnName("  "));
    }

    // ================================================================== validateRowNumber

    @Test
    public void rowNumberAcceptsZeroAndPositive() {
        CSVValidator.validateRowNumber(0);
        CSVValidator.validateRowNumber(1);
        CSVValidator.validateRowNumber(Integer.MAX_VALUE);
    }

    @Test
    public void rowNumberRejectsNegative() {
        String message = "Row number cannot be negative";
        assertRejected(message, () -> CSVValidator.validateRowNumber(-1));
        assertRejected(message, () -> CSVValidator.validateRowNumber(Integer.MIN_VALUE));
    }

    // ================================================================== validateHeaders

    @Test
    public void headersAcceptUniqueNames() {
        CSVValidator.validateHeaders(new String[]{"TradeId"});
        CSVValidator.validateHeaders(new String[]{"TradeId", "Ccy", "Amount"});
    }

    @Test
    public void headersRejectNullAndEmptyArray() {
        String message = "Headers cannot be null or empty";
        assertRejected(message, () -> CSVValidator.validateHeaders(null));
        assertRejected(message, () -> CSVValidator.validateHeaders(new String[0]));
    }

    @Test
    public void headersRejectBlankNames() {
        String message = "Header names cannot be blank";
        assertRejected(message, () -> CSVValidator.validateHeaders(new String[]{"Id", null}));
        assertRejected(message, () -> CSVValidator.validateHeaders(new String[]{"", "Id"}));
        assertRejected(message, () -> CSVValidator.validateHeaders(new String[]{"Id", "  "}));
    }

    @Test
    public void headersRejectDuplicates() {
        assertRejected("Duplicate header : Id",
                () -> CSVValidator.validateHeaders(new String[]{"Id", "Ccy", "Id"}));
    }

    @Test
    public void headersAreCaseAndSpaceSensitive() {
        // "Id", "ID" and "Id " are different columns, so none of them count as a duplicate
        CSVValidator.validateHeaders(new String[]{"Id", "ID", "Id "});
    }

    @Test
    public void headersReportBlankBeforeLaterDuplicate() {
        assertRejected("Header names cannot be blank",
                () -> CSVValidator.validateHeaders(new String[]{"Id", "", "Id"}));
    }

    // ================================================================== validateRows

    @Test
    public void rowsAcceptEmptyAndNonEmptyLists() {
        CSVValidator.validateRows(Collections.emptyList());
        CSVValidator.validateRows(new ArrayList<>());
        CSVValidator.validateRows(List.of(List.of("T1", "USD")));
    }

    @Test
    public void rowsRejectNull() {
        assertRejected("Rows cannot be null", () -> CSVValidator.validateRows(null));
    }

    // ================================================================== CSVManager uses the validator

    private final CSVManager csv = new CSVManager();

    @Test
    public void managerRejectsBadArgumentsBeforeTouchingTheFile() {
        // the path does not exist, so any message other than the validator's means validation was skipped
        String missing = "does-not-exist.csv";
        assertRejected("CSV file path cannot be null or empty", () -> csv.readCsv(" "));
        assertRejected("CSV file path cannot be null or empty", () -> csv.appendRow(null, List.of("x")));
        assertRejected("Row number cannot be negative", () -> csv.readRow(missing, -1));
        assertRejected("Row number cannot be negative", () -> csv.deleteRow(missing, -1));
        assertRejected("Row number cannot be negative", () -> csv.updateCell(missing, -1, "Ccy", "USD"));
        assertRejected("Column name cannot be null or empty", () -> csv.readCell(missing, 0, ""));
        assertRejected("Column name cannot be null or empty",
                () -> csv.findRowsByColumnValue(missing, null, "USD"));
        assertRejected("Headers cannot be null or empty", () -> csv.writeCsv(missing, null, List.of()));
        assertRejected("Duplicate header : A",
                () -> csv.writeCsv(missing, new String[]{"A", "A"}, List.of()));
        assertRejected("Rows cannot be null", () -> csv.writeCsv(missing, new String[]{"A"}, null));
    }
}
