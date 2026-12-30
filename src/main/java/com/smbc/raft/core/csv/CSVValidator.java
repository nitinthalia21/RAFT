package com.smbc.raft.core.csv;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CSVValidator {

    private CSVValidator() {
    }

    public static void validateFilePath(String filePath) {
        if (filePath == null || filePath.trim().isEmpty()) {
            throw new CSVException("CSV file path cannot be null or empty");
        }
    }

    public static void validateColumnName(String columnName) {
        if (columnName == null || columnName.trim().isEmpty()) {
            throw new CSVException("Column name cannot be null or empty");
        }
    }

    public static void validateRowNumber(int rowNumber) {
        if (rowNumber < 0) {
            throw new CSVException("Row number cannot be negative");
        }
    }

    /** Also rejects blank and duplicate names, which would make the columns ambiguous. */
    public static void validateHeaders(String[] headers) {
        if (headers == null || headers.length == 0) {
            throw new CSVException("Headers cannot be null or empty");
        }
        Set<String> seen = new HashSet<>();
        for (String header : headers) {
            if (header == null || header.trim().isEmpty()) {
                throw new CSVException("Header names cannot be blank");
            }
            if (!seen.add(header)) {
                throw new CSVException("Duplicate header : " + header);
            }
        }
    }

    public static void validateRows(List<List<String>> rows) {
        if (rows == null) {
            throw new CSVException("Rows cannot be null");
        }
    }
}
