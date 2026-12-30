package com.smbc.raft.core.csv;

import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;

/**
 * Read, search, write and edit CSV files.
 * Row numbers are 0-based and exclude the header (0 = first data row = Excel row 2).
 * Format: comma, double quote, CRLF line ending, UTF-8; a null value is written as an empty cell.
 */
public class CSVManager {

    // ================================================================== read

    public String readCell(String filePath, int rowNumber, String columnName) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateRowNumber(rowNumber);
        CSVValidator.validateColumnName(columnName);

        try (CSVParser parser = CSVUtils.loadParser(Paths.get(filePath))) {
            List<CSVRecord> records = parser.getRecords();
            if (rowNumber >= records.size()) {
                throw new CSVException("Row number out of bounds : " + rowNumber);
            }
            CSVRecord record = records.get(rowNumber);
            if (!record.isMapped(columnName)) {
                throw new CSVException("Column not found : " + columnName);
            }
            return record.get(columnName);
        } catch (IOException e) {
            throw new CSVException("Failed to read cell", e);
        }
    }

    public Map<String, String> readRow(String filePath, int rowNumber) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateRowNumber(rowNumber);

        try (CSVParser parser = CSVUtils.loadParser(Paths.get(filePath))) {
            List<CSVRecord> records = parser.getRecords();
            if (rowNumber >= records.size()) {
                throw new CSVException("Row number out of bounds : " + rowNumber);
            }
            return records.get(rowNumber).toMap();
        } catch (IOException e) {
            throw new CSVException("Failed to read row", e);
        }
    }

    public List<Map<String, String>> readCsv(String filePath) {
        CSVValidator.validateFilePath(filePath);

        try (CSVParser parser = CSVUtils.loadParser(Paths.get(filePath))) {
            List<Map<String, String>> result = new ArrayList<>();
            for (CSVRecord record : parser.getRecords()) {
                result.add(record.toMap());
            }
            return result;
        } catch (IOException e) {
            throw new CSVException("Failed to read CSV", e);
        }
    }

    public List<Map<String, String>> findRowsByColumnValue(String filePath, String columnName,
                                                           String value) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateColumnName(columnName);

        try (CSVParser parser = CSVUtils.loadParser(Paths.get(filePath))) {
            if (!parser.getHeaderNames().contains(columnName)) {
                throw new CSVException("Column not found : " + columnName);
            }
            List<Map<String, String>> results = new ArrayList<>();
            for (CSVRecord record : parser.getRecords()) {
                // Objects.equals: a null value is allowed and simply matches nothing
                if (Objects.equals(value, record.get(columnName))) {
                    results.add(record.toMap());
                }
            }
            return results;
        } catch (IOException e) {
            throw new CSVException("Search operation failed", e);
        }
    }

    // ================================================================== write (original)

    public void writeCsv(String filePath, String[] headers, List<List<String>> rows) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateHeaders(headers);
        CSVValidator.validateRows(rows);
        writeRows(filePath, Arrays.asList(headers), rows);
    }

    public void appendRow(String filePath, List<String> row) {
        CSVValidator.validateFilePath(filePath);
        Path file = Paths.get(filePath);

        try {
            // without this, a file that does not end with a newline gets the row glued to its last line
            boolean newLineNeeded = Files.exists(file) && !CSVUtils.endsWithNewLine(file);
            try (Writer writer = Files.newBufferedWriter(file, CSVUtils.CHARSET,
                    StandardOpenOption.APPEND);
                 CSVPrinter printer = CSVUtils.createPrinter(writer, null)) {
                if (newLineNeeded) {
                    printer.println();
                }
                printer.printRecord(row);
            }
        } catch (IOException e) {
            throw new CSVException("Failed to append row", e);
        }
    }

    // ================================================================== write data (new)

    /**
     * Writes rows to a CSV file. Every row must be the same kind:
     * <ul>
     *   <li>Map  - keys are the headers, in first-seen order. A missing key gives an empty cell.</li>
     *   <li>Set  - the first Set holds the header names. Use LinkedHashSet or TreeSet.</li>
     *   <li>List - the first List holds the header names.</li>
     * </ul>
     * Pass headers to set the column order (Maps) or to supply the header row (Sets, Lists).
     * <pre>
     * csv.write("out/trades.csv", listOfMaps);
     * csv.write("out/trades.csv", listOfMaps, "Ccy", "Id");
     * csv.write("out/trades.csv", listOfSets, "Id", "Ccy");
     * </pre>
     */
    public void write(String filePath, List<?> rows, String... headers) {
        if (rows == null) {
            throw new CSVException("Rows cannot be null");
        }
        String[] given = headers == null || headers.length == 0 ? null : headers;
        String type = rowType(rows);
        if ("Map".equals(type)) {
            writeListOfMaps(filePath, castRows(rows), given == null ? null : Arrays.asList(given));
        } else if ("Set".equals(type)) {
            writeListOfSets(filePath, castRows(rows), given);
        } else {
            writeTable(filePath, castRows(rows), given);                          // List of Lists
        }
    }

    /**
     * Writes a 2D array (String[][] or Object[][]). The first row holds the header names,
     * unless headers are passed.
     * <pre>
     * csv.write("out/trades.csv", data);
     * csv.write("out/trades.csv", data, "Id", "Price");
     * </pre>
     */
    public void write(String filePath, Object[][] data, String... headers) {
        write2DArray(filePath, data, headers == null || headers.length == 0 ? null : headers);
    }

    // ================================================================== edit

    public void updateCell(String filePath, int rowNumber, String columnName, String newValue) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateRowNumber(rowNumber);
        CSVValidator.validateColumnName(columnName);

        Path originalFile = Paths.get(filePath);
        Path tempFile = CSVUtils.createTempFile(originalFile);
        try (CSVParser parser = CSVUtils.loadParser(originalFile);
             Writer writer = Files.newBufferedWriter(tempFile, CSVUtils.CHARSET);
             CSVPrinter printer = CSVUtils.createPrinter(writer, parser.getHeaderNames())) {

            // checked up front: an unknown column used to rewrite the file unchanged and "succeed"
            if (!parser.getHeaderNames().contains(columnName)) {
                throw new CSVException("Column not found : " + columnName);
            }
            List<CSVRecord> records = parser.getRecords();
            if (rowNumber >= records.size()) {
                throw new CSVException("Row number out of bounds : " + rowNumber);
            }
            for (int i = 0; i < records.size(); i++) {
                CSVRecord record = records.get(i);
                List<String> row = new ArrayList<>();
                for (String header : parser.getHeaderNames()) {
                    if (i == rowNumber && header.equals(columnName)) {
                        row.add(newValue);
                    } else {
                        row.add(record.get(header));
                    }
                }
                printer.printRecord(row);
            }
        } catch (CSVException e) {
            CSVUtils.deleteTempFile(tempFile);
            throw e;
        } catch (Exception e) {
            CSVUtils.deleteTempFile(tempFile);
            throw new CSVException("Failed to update CSV", e);
        }
        CSVUtils.replaceOriginalFile(tempFile, originalFile);
    }

    public void deleteRow(String filePath, int rowNumber) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateRowNumber(rowNumber);

        Path originalFile = Paths.get(filePath);
        Path tempFile = CSVUtils.createTempFile(originalFile);
        try (CSVParser parser = CSVUtils.loadParser(originalFile);
             Writer writer = Files.newBufferedWriter(tempFile, CSVUtils.CHARSET);
             CSVPrinter printer = CSVUtils.createPrinter(writer, parser.getHeaderNames())) {

            List<CSVRecord> records = parser.getRecords();
            if (rowNumber >= records.size()) {
                throw new CSVException("Row number out of bounds : " + rowNumber);
            }
            for (int i = 0; i < records.size(); i++) {
                if (i == rowNumber) {
                    continue;
                }
                CSVRecord record = records.get(i);
                List<String> row = new ArrayList<>();
                for (String header : parser.getHeaderNames()) {
                    row.add(record.get(header));
                }
                printer.printRecord(row);
            }
        } catch (CSVException e) {
            CSVUtils.deleteTempFile(tempFile);
            throw e;
        } catch (Exception e) {
            CSVUtils.deleteTempFile(tempFile);
            throw new CSVException("Failed to delete row", e);
        }
        CSVUtils.replaceOriginalFile(tempFile, originalFile);
    }

    // ================================================================== internals

    /** Every row must be the same kind, so a mixed list fails with a clear message. */
    private static String rowType(List<?> rows) {
        String type = null;
        for (int i = 0; i < rows.size(); i++) {
        Object row = rows.get(i);
        String kind = row instanceof Map ? "Map" : row instanceof Set ? "Set"
                : row instanceof List ? "List" : null;
        if (kind == null) {
            throw new CSVException("Row " + i + " is " + (row == null ? "null"
                    : "a " + row.getClass().getSimpleName()) + "; use Maps, Sets or Lists");
        }
        if (type != null && !type.equals(kind)) {
            throw new CSVException("Row " + i + " is a " + kind + " but earlier rows are " + type);
        }
        type = kind;
        }
        return type == null ? "List" : type;
    }

    @SuppressWarnings("unchecked")
    private static <T> T castRows(List<?> rows) {
        return (T) rows;
    }

    /** @param headers column order and selection; null = every key in first-seen order */
    private void writeListOfMaps(String filePath, List<? extends Map<String, ?>> rows,
                             List<String> headers) {
        CSVValidator.validateFilePath(filePath);
        List<String> columns = headers == null || headers.isEmpty() ? keysOf(rows) : headers;
        CSVValidator.validateHeaders(columns.toArray(new String[0]));

        List<List<String>> text = new ArrayList<>(rows.size());
        for (Map<String, ?> row : rows) {
        List<String> cells = new ArrayList<>(columns.size());
        for (String column : columns) {
            cells.add(row.containsKey(column) ? CSVUtils.toText(row.get(column)) : "");
        }
        text.add(cells);
        }
        writeRows(filePath, columns, text);
    }

    /**
     * A HashSet has no fixed order, so its values could land in the wrong columns, and it is
     * rejected. A Set cannot hold the same value twice, so such a row ends up too short.
     */
    private void writeListOfSets(String filePath, List<? extends Set<?>> rows, String[] headers) {
        List<List<?>> table = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
        Set<?> set = rows.get(i);
        if (!hasFixedOrder(set)) {
            throw new CSVException("Row " + i + " is a " + set.getClass().getSimpleName()
                    + ", which has no fixed order; use LinkedHashSet or TreeSet");
        }
        table.add(new ArrayList<>(set));
        }
        writeTable(filePath, table, headers);
    }

    /** @param headers header names; null = the first inner array is the header row */
    private void write2DArray(String filePath, Object[][] data, String[] headers) {
        if (data == null) {
        throw new CSVException("2D array cannot be null");
        }
        List<List<?>> table = new ArrayList<>(data.length);
        for (int i = 0; i < data.length; i++) {
        if (data[i] == null) {
            throw new CSVException("Row " + i + " is null");
        }
        table.add(Arrays.asList(data[i]));
        }
        writeTable(filePath, table, headers);
    }

    /** Rows of values; headers == null means the first row holds the header names. */
    private void writeTable(String filePath, List<List<?>> rows, String[] headers) {
        CSVValidator.validateFilePath(filePath);
        List<String> columns;
        int firstDataRow;
        if (headers == null) {
        if (rows.isEmpty()) {
            throw new CSVException("No header: pass headers or put them in the first row");
        }
        columns = new ArrayList<>();
        for (Object name : rows.get(0)) {
            columns.add(CSVUtils.toText(name));
        }
        firstDataRow = 1;
        } else {
        columns = Arrays.asList(headers);
        firstDataRow = 0;
        }
        CSVValidator.validateHeaders(columns.toArray(new String[0]));

        List<List<String>> text = new ArrayList<>(rows.size());
        for (int i = firstDataRow; i < rows.size(); i++) {
        List<?> row = rows.get(i);
        if (row.size() != columns.size()) {
            throw new CSVException("Row " + (i - firstDataRow) + " has " + row.size()
                    + " values but there are " + columns.size() + " headers");
        }
        List<String> cells = new ArrayList<>(row.size());
        for (Object value : row) {
            cells.add(CSVUtils.toText(value));
        }
        text.add(cells);
        }
        writeRows(filePath, columns, text);
    }

    /**
     * The one write path for writeCsv and write: unique temp file, createPrinter, then
     * replaceOriginalFile. On any failure the temp file is removed and an existing target is
     * left untouched.
     */
    private void writeRows(String filePath, List<String> headers, List<List<String>> rows) {
        Path target = Paths.get(filePath).toAbsolutePath();

        try {
            Files.createDirectories(target.getParent());
        } catch (IOException e) {
            throw new CSVException("Failed to create folder for " + target, e);
        }
        Path tempFile = CSVUtils.createTempFile(target);
        try (Writer writer = Files.newBufferedWriter(tempFile, CSVUtils.CHARSET);
             CSVPrinter printer = CSVUtils.createPrinter(writer, headers)) {
            for (List<String> row : rows) {
                printer.printRecord(row);
            }
        } catch (Exception e) {
            CSVUtils.deleteTempFile(tempFile);
            throw new CSVException("Failed to write CSV", e);
        }
        CSVUtils.replaceOriginalFile(tempFile, target);
    }

    private static List<String> keysOf(List<? extends Map<String, ?>> rows) {
        Set<String> keys = new LinkedHashSet<>();
        for (Map<String, ?> row : rows) {
        keys.addAll(row.keySet());
        }
        return new ArrayList<>(keys);
    }

    /** LinkedHashSet, TreeSet and EnumSet keep a fixed order; HashSet and Set.of do not. */
    private static boolean hasFixedOrder(Collection<?> set) {
        return set.size() <= 1 || set instanceof LinkedHashSet || set instanceof SortedSet
            || set instanceof EnumSet;
    }
}
