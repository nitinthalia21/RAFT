package com.smbc.raft.core.csv;

import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.export.CsvExporter;
import com.smbc.raft.core.csv.export.ExportOptions;
import com.smbc.raft.core.csv.export.ExportResult;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Read, search and edit CSV files.
 * Row numbers are 0-based and exclude the header (0 = first data row = Excel row 2).
 * Every original method keeps its signature.
 */
public class CSVManager {

    private final CsvSettings settings;

    /** Original behaviour: comma, double quote, CRLF, UTF-8. */
    public CSVManager() {
        this(CsvSettings.DEFAULT);
    }

    /** New: any delimiter, line ending, encoding, trimming, header case, comments. */
    public CSVManager(CsvSettings settings) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
    }

    // ================================================================== read (original)

    public String readCell(String filePath, int rowNumber, String columnName) {
        CSVValidator.validateColumnName(columnName);
        CSVValidator.validateRowNumber(rowNumber);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            CSVUtils.requireColumn(parser, columnName, file);
            CSVRecord record = findRecord(parser, rowNumber, file);
            return record.isSet(columnName) ? record.get(columnName) : null;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    public Map<String, String> readRow(String filePath, int rowNumber) {
        CSVValidator.validateRowNumber(rowNumber);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            return findRecord(parser, rowNumber, file).toMap();
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    public List<Map<String, String>> readCsv(String filePath) {
        List<Map<String, String>> rows = new ArrayList<>();
        forEachRow(filePath, rows::add);
        return rows;
    }

    public List<Map<String, String>> findRowsByColumnValue(String filePath, String columnName,
                                                           String value) {
        CSVValidator.validateColumnName(columnName);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            CSVUtils.requireColumn(parser, columnName, file);
            List<Map<String, String>> results = new ArrayList<>();
            for (CSVRecord record : parser) {
                String actual = record.isSet(columnName) ? record.get(columnName) : null;
                if (Objects.equals(value, actual)) {
                    results.add(record.toMap());
                }
            }
            return results;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    // ================================================================== read (new)

    public List<String> getHeaders(String filePath) {
        return CSVUtils.readHeaders(CSVValidator.validateReadableFile(filePath), settings);
    }

    /** All values of one column, in file order (null where a row is too short). */
    public List<String> readColumn(String filePath, String columnName) {
        CSVValidator.validateColumnName(columnName);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            CSVUtils.requireColumn(parser, columnName, file);
            List<String> values = new ArrayList<>();
            for (CSVRecord record : parser) {
                values.add(record.isSet(columnName) ? record.get(columnName) : null);
            }
            return values;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    /** Streams every row to the action without loading the file; returns the row count. */
    public int forEachRow(String filePath, Consumer<Map<String, String>> action) {
        Objects.requireNonNull(action, "action must not be null");
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            int count = 0;
            for (CSVRecord record : parser) {
                action.accept(record.toMap());
                count++;
            }
            return count;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    public int countRows(String filePath) {
        return forEachRow(filePath, row -> { });
    }

    /** Any condition, for example: row -> "USD".equals(row.get("Ccy")) && !row.get("Id").isEmpty() */
    public List<Map<String, String>> findRows(String filePath, Predicate<Map<String, String>> filter) {
        Objects.requireNonNull(filter, "filter must not be null");
        List<Map<String, String>> results = new ArrayList<>();
        forEachRow(filePath, row -> {
            if (filter.test(row)) {
                results.add(row);
            }
        });
        return results;
    }

    // ================================================================== write (original)

    /** Original behaviour kept: replaces an existing file. Now written safely via a temp file. */
    public void writeCsv(String filePath, String[] headers, List<List<String>> rows) {
        writeCsv(filePath, headers, rows, true);
    }

    /** New: overwrite = false refuses to replace an existing file. */
    public void writeCsv(String filePath, String[] headers, List<List<String>> rows,
                         boolean overwrite) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateHeaders(headers);
        CSVValidator.validateRows(rows, headers.length);
        CSVUtils.writeSafely(Paths.get(filePath), overwrite, settings, writer -> {
            CSVPrinter printer = CSVUtils.createPrinter(writer, Arrays.asList(headers), settings);
            for (List<String> row : rows) {
                printer.printRecord(row);
            }
            printer.flush();
            return null;
        });
    }

    // ================================================================== write data (new)

    /**
     * List of Maps: each Map is one row and its keys are the headers, in first-seen order.
     * Values keep their meaning: "00123" stays 00123, 1500.50 stays 1500.50, null -> nullValue.
     */
    public ExportResult writeListOfMaps(String filePath, List<? extends Map<String, ?>> rows) {
        return writeListOfMaps(filePath, rows, null, true);
    }

    /**
     * @param columns   column order and selection; null or empty = every key, first-seen order
     * @param overwrite false refuses to replace an existing file
     */
    public ExportResult writeListOfMaps(String filePath, List<? extends Map<String, ?>> rows,
                                        List<String> columns, boolean overwrite) {
        requireRows(rows);
        ExportOptions.ExportOptionsBuilder options = ExportOptions.builder()
                .shape(ExportOptions.Shape.LIST_OF_MAPS);
        if (columns != null && !columns.isEmpty()) {
            CSVValidator.validateHeaders(columns.toArray(String[]::new));
            options.columns(columns);
        }
        return export(filePath, CsvExporter.Input.of(rows), options, overwrite);
    }

    /**
     * List of Sets: each Set is one row. The first Set holds the header names.
     * Use LinkedHashSet or TreeSet: a HashSet has no fixed order and is rejected.
     * Note that a Set cannot hold the same value twice in one row.
     */
    public ExportResult writeListOfSets(String filePath, List<? extends Set<?>> rows) {
        return writeListOfSets(filePath, rows, null, true);
    }

    /** @param headers header names; null = the first Set is the header row */
    public ExportResult writeListOfSets(String filePath, List<? extends Set<?>> rows, String[] headers,
                                        boolean overwrite) {
        requireRows(rows);
        return export(filePath, CsvExporter.Input.of(rows), rowsOptions(headers), overwrite);
    }

    /** 2D array (String[][] or Object[][]): the first inner array holds the header names. */
    public ExportResult write2DArray(String filePath, Object[][] data) {
        return write2DArray(filePath, data, null, true);
    }

    /** @param headers header names; null = the first inner array is the header row */
    public ExportResult write2DArray(String filePath, Object[][] data, String[] headers,
                                     boolean overwrite) {
        if (data == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "2D array cannot be null");
        }
        return export(filePath, CsvExporter.Input.of(data), rowsOptions(headers), overwrite);
    }

    private static ExportOptions.ExportOptionsBuilder rowsOptions(String[] headers) {
        ExportOptions.ExportOptionsBuilder options = ExportOptions.builder()
                .shape(ExportOptions.Shape.LIST_OF_LISTS);
        if (headers != null) {
            CSVValidator.validateHeaders(headers);
            options.firstRowIsHeader(false).columns(Arrays.asList(headers));
        }
        return options;
    }

    private static void requireRows(List<?> rows) {
        if (rows == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Rows cannot be null");
        }
    }

    /** Same rules as CsvExporter: safe temp-file write, fail fast with a clear error code. */
    private ExportResult export(String filePath, CsvExporter.Input input,
                                ExportOptions.ExportOptionsBuilder options, boolean overwrite) {
        CSVValidator.validateFilePath(filePath);
        return new CsvExporter().toFile(input, Paths.get(filePath),
                options.settings(settings).overwrite(overwrite).build());
    }

    public void appendRow(String filePath, List<String> row) {
        appendRows(filePath, Collections.singletonList(row));
    }

    /** New: appends several rows in one go; every row must match the header width. */
    public void appendRows(String filePath, List<List<String>> rows) {
        Path file = CSVValidator.validateReadableFile(filePath);
        List<String> headers = CSVUtils.readHeaders(file, settings);
        CSVValidator.validateRows(rows, headers.size());
        try {
            boolean newLineNeeded = !CSVUtils.endsWithNewLine(file);
            try (Writer writer = Files.newBufferedWriter(file, settings.charset(),
                    StandardOpenOption.APPEND)) {
                CSVPrinter printer = CSVUtils.createPrinter(writer, null, settings);
                if (newLineNeeded) {
                    printer.println();
                }
                for (List<String> row : rows) {
                    printer.printRecord(row);
                }
                printer.flush();
            }
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to append row to " + file, e);
        }
    }

    public void updateCell(String filePath, int rowNumber, String columnName, String newValue) {
        CSVValidator.validateRowNumber(rowNumber);
        int[] index = {0};
        Path file = Paths.get(filePath);
        updateWhere(filePath, columnName, newValue, row -> index[0]++ == rowNumber,
                (changed, total) -> {
                    if (changed == 0) {
                        throw outOfBounds(rowNumber, total, file);
                    }
                });
    }

    /** New: sets one column on every row that matches; returns how many rows changed. */
    public int updateCells(String filePath, Predicate<Map<String, String>> where, String columnName,
                           String newValue) {
        Objects.requireNonNull(where, "where must not be null");
        return updateWhere(filePath, columnName, newValue, where, (changed, total) -> { });
    }

    public void deleteRow(String filePath, int rowNumber) {
        CSVValidator.validateRowNumber(rowNumber);
        int[] index = {0};
        Path file = Paths.get(filePath);
        deleteWhere(filePath, row -> index[0]++ == rowNumber, (removed, total) -> {
            if (removed == 0) {
                throw outOfBounds(rowNumber, total, file);
            }
        });
    }

    /** New: deletes every row that matches; returns how many rows were removed. */
    public int deleteRows(String filePath, Predicate<Map<String, String>> where) {
        Objects.requireNonNull(where, "where must not be null");
        return deleteWhere(filePath, where, (removed, total) -> { });
    }

    // ================================================================== internals

    /** Runs inside the rewrite: throwing here discards the temp file and keeps the original. */
    @FunctionalInterface
    private interface AfterRewrite {
        void check(int matched, int totalRows);
    }

    private int updateWhere(String filePath, String columnName, String newValue,
                            Predicate<Map<String, String>> where, AfterRewrite after) {
        CSVValidator.validateColumnName(columnName);
        Path file = CSVValidator.validateReadableFile(filePath);
        return rewrite(file, (parser, printer) -> {
            int column = CSVUtils.requireColumn(parser, columnName, file);
            int changed = 0;
            int total = 0;
            for (CSVRecord record : parser) {
                total++;
                List<String> row = new ArrayList<>(record.toList());
                if (where.test(record.toMap())) {
                    if (column >= row.size()) {
                        throw new CSVException(ErrorCode.ROW_WIDTH_MISMATCH, "Row "
                                + (record.getRecordNumber() - 1) + " has no value for column '"
                                + columnName + "' in " + file);
                    }
                    row.set(column, newValue);
                    changed++;
                }
                printer.printRecord(row);
            }
            after.check(changed, total);
            return changed;
        });
    }

    private int deleteWhere(String filePath, Predicate<Map<String, String>> where,
                            AfterRewrite after) {
        Path file = CSVValidator.validateReadableFile(filePath);
        return rewrite(file, (parser, printer) -> {
            int removed = 0;
            int total = 0;
            for (CSVRecord record : parser) {
                total++;
                if (where.test(record.toMap())) {
                    removed++;
                } else {
                    printer.printRecord(record.toList());
                }
            }
            after.check(removed, total);
            return removed;
        });
    }

    @FunctionalInterface
    private interface RowRewriter {
        int apply(CSVParser parser, CSVPrinter printer) throws IOException;
    }

    /** Thrown inside a rewrite that matched nothing, so the original file is left untouched. */
    private static final class NothingChanged extends RuntimeException {
        private static final long serialVersionUID = 1L;

        NothingChanged() {
            super(null, null, false, false);
        }
    }

    /**
     * Streams the file into a temp copy and replaces the original only when at least one row
     * changed and nothing failed. Returns the number of rows changed.
     */
    private int rewrite(Path file, RowRewriter rewriter) {
        try {
            return CSVUtils.writeSafely(file, true, settings, writer -> {
                try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
                    CSVPrinter printer = CSVUtils.createPrinter(writer, parser.getHeaderNames(),
                            settings);
                    int changed = rewriter.apply(parser, printer);
                    if (changed == 0) {
                        throw new NothingChanged();
                    }
                    printer.flush();
                    return changed;
                }
            });
        } catch (NothingChanged e) {
            return 0;
        }
    }

    private static CSVRecord findRecord(CSVParser parser, int rowNumber, Path file) {
        int count = 0;
        for (CSVRecord record : parser) {
            if (count == rowNumber) {
                return record;
            }
            count++;
        }
        throw outOfBounds(rowNumber, count, file);
    }

    private static CSVException outOfBounds(int rowNumber, int rowCount, Path file) {
        return new CSVException(ErrorCode.ROW_OUT_OF_BOUNDS,
                "Row " + rowNumber + " out of bounds (data rows = " + rowCount + ") in " + file);
    }

    private static CSVException readError(Path file, IOException e) {
        return new CSVException(ErrorCode.READ_ERROR, "Failed to read CSV file " + file, e);
    }
}
