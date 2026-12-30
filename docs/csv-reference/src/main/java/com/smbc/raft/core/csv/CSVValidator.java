package com.smbc.raft.core.csv;

import com.smbc.raft.core.csv.CSVException.ErrorCode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Input checks. Original methods keep their signatures; new ones are additions. */
public final class CSVValidator {

    private CSVValidator() {
    }

    public static void validateFilePath(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "CSV file path cannot be null or empty");
        }
    }

    /** New: path is set, the file exists and is readable. */
    public static Path validateReadableFile(String filePath) {
        validateFilePath(filePath);
        Path file = Paths.get(filePath);
        if (!Files.isRegularFile(file)) {
            throw new CSVException(ErrorCode.FILE_NOT_FOUND,
                    "CSV file not found: " + file.toAbsolutePath());
        }
        if (!Files.isReadable(file)) {
            throw new CSVException(ErrorCode.READ_ERROR,
                    "CSV file is not readable: " + file.toAbsolutePath());
        }
        return file;
    }

    public static void validateColumnName(String columnName) {
        if (columnName == null || columnName.isBlank()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Column name cannot be null or empty");
        }
    }

    public static void validateRowNumber(int rowNumber) {
        if (rowNumber < 0) {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "Row number cannot be negative: " + rowNumber);
        }
    }

    /** Now also rejects blank and duplicate header names. */
    public static void validateHeaders(String[] headers) {
        if (headers == null || headers.length == 0) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Headers cannot be null or empty");
        }
        Set<String> seen = new HashSet<>();
        for (String header : headers) {
            if (header == null || header.isBlank()) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "Header names cannot be blank");
            }
            if (!seen.add(header)) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "Duplicate header: " + header);
            }
        }
    }

    /** Original signature: null check only. */
    public static void validateRows(List<List<String>> rows) {
        if (rows == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Rows cannot be null");
        }
    }

    /** New: null check plus every row must have one value per header. */
    public static void validateRows(List<List<String>> rows, int headerCount) {
        validateRows(rows);
        for (int i = 0; i < rows.size(); i++) {
            validateRow(rows.get(i), headerCount, i);
        }
    }

    public static void validateRow(List<String> row, int headerCount, int index) {
        int size = row == null ? 0 : row.size();
        if (size != headerCount) {
            throw new CSVException(ErrorCode.ROW_WIDTH_MISMATCH, "Row " + index + " has " + size
                    + " values but there are " + headerCount + " headers");
        }
    }
}
