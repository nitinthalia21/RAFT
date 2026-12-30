package com.smbc.raft.core.csv.export;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.CSVUtils;
import com.smbc.raft.core.csv.CSVValidator;
import com.smbc.raft.core.csv.export.ExportOptions.ArrayMode;
import com.smbc.raft.core.csv.export.ExportOptions.ErrorMode;
import com.smbc.raft.core.csv.export.ExportOptions.InjectionMode;
import com.smbc.raft.core.csv.export.ExportOptions.MissingField;
import com.smbc.raft.core.csv.export.ExportOptions.Shape;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Exports a List, Set, Map, 2D array, .json, .xml, .xlsx or .xls file to CSV.
 * .xlsx is streamed row by row; everything else is read in memory.
 */
public final class CsvExporter {

    private static final Pattern NUMBER = Pattern.compile("[+-]?\\d+(\\.\\d+)?([eE][+-]?\\d+)?");

    /** What to export. POJOs are not accepted: convert them to a Map first. */
    public record Input(Object payload) {

        public Input {
            if (payload == null) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "Input must not be null");
            }
        }

        /** List, Set, List of Maps, List of Lists, Set of Maps ... */
        public static Input of(Collection<?> data) {
            return new Input(data);
        }

        /** Map of Maps, Map of Lists, or a simple Map. */
        public static Input of(Map<?, ?> data) {
            return new Input(data);
        }

        /** String[][] or Object[][]: each inner array is one row. */
        public static Input of(Object[][] rows) {
            if (rows == null) {
                return new Input(null);
            }
            List<List<Object>> list = new ArrayList<>(rows.length);
            for (Object[] row : rows) {
                list.add(row == null ? null : Arrays.asList(row));
            }
            return new Input(list);
        }

        /** .json, .xml, .xlsx or .xls, chosen by extension. */
        public static Input file(Path file) {
            return new Input(file);
        }
    }

    private record Row(int index, Map<String, Object> values) {
    }

    // ================================================================== public API

    /** Writes the CSV file safely (temp file, then move) and returns the counts. */
    public ExportResult toFile(Input input, Path target, ExportOptions options) {
        Objects.requireNonNull(options, "options must not be null");
        CSVValidator.validateFilePath(target == null ? null : target.toString());
        ExportResult result = CSVUtils.writeSafely(target, options.isOverwrite(),
                options.getSettings(), writer -> write(input, writer, options));
        return result.withOutput(target.toAbsolutePath().normalize());
    }

    /** Returns the CSV as a String (handy in tests and small evidence files). */
    public String toCsvString(Input input, ExportOptions options) {
        StringWriter out = new StringWriter();
        write(input, out, options);
        return out.toString();
    }

    /** Writes CSV to the writer; the caller owns and closes it. */
    public ExportResult write(Input input, Writer out, ExportOptions o) {
        Objects.requireNonNull(input, "input must not be null");
        Objects.requireNonNull(out, "out must not be null");
        Objects.requireNonNull(o, "options must not be null");
        Output output = new Output(out, o);
        if (input.payload() instanceof Path file) {
            Path source = requireFile(file);
            String type = extension(source);
            if (type.equals("xlsx") || type.equals("xls")) {
                ExcelReader.read(source, o, output);                     // rows pushed one by one
                return output.finish();
            }
            Object data = type.equals("json") ? SourceParser.parseJson(source, o)
                    : SourceParser.parseXml(source, o);
            exportInMemory(data, o, output);
        } else {
            exportInMemory(input.payload(), o, output);
        }
        return output.finish();
    }

    // ================================================================== in-memory path

    private static void exportInMemory(Object data, ExportOptions o, Output output) {
        List<Row> rows = toRows(resolvePath(data, o.getRecordPath()), o, output);
        List<Row> flat = new ArrayList<>(rows.size());
        for (Row row : rows) {
            try {
                flat.add(new Row(row.index(), flatten(row.values(), o)));
            } catch (CSVException e) {
                output.reject(row.index(), e.getCode(), e.getMessage());
            }
        }
        output.start(resolveColumns(flat, o));
        for (Row row : flat) {
            output.row(row.index(), row.values());
        }
    }

    private static List<Row> toRows(Object data, ExportOptions o, Output errors) {
        Shape shape = o.getShape() == Shape.AUTO ? detect(data) : o.getShape();
        return switch (shape) {
            case LIST_OF_MAPS -> listOfMaps(asCollection(data, shape), errors);
            case LIST_OF_LISTS -> listOfLists(asCollection(data, shape), o, errors);
            case SIMPLE_LIST -> simpleList(asCollection(data, shape), o, errors);
            case MAP_OF_MAPS -> mapOfMaps(asMap(data, shape), o, errors);
            case MAP_OF_LISTS -> mapOfLists(asMap(data, shape));
            case SINGLE_ROW -> List.of(new Row(0, stringKeys(asMap(data, shape))));
            case KEY_VALUE -> keyValue(asMap(data, shape), o);
            case AUTO -> throw new IllegalStateException("AUTO is resolved above");
        };
    }

    static Shape detect(Object data) {
        if (data instanceof Collection<?> items) {
            Object first = items.stream().filter(Objects::nonNull).findFirst().orElse(null);
            if (first instanceof Map) {
                return Shape.LIST_OF_MAPS;
            }
            return first instanceof Collection ? Shape.LIST_OF_LISTS : Shape.SIMPLE_LIST;
        }
        if (data instanceof Map<?, ?> map) {
            if (!map.isEmpty() && map.values().stream().allMatch(v -> v instanceof Map)) {
                return Shape.MAP_OF_MAPS;
            }
            if (!map.isEmpty() && map.values().stream().allMatch(v -> v instanceof Collection)) {
                return Shape.MAP_OF_LISTS;
            }
            return Shape.SINGLE_ROW;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE, "Unsupported input " + typeOf(data)
                + ". Supported: List, Set, Map, 2D array, .json, .xml, .xlsx, .xls");
    }

    static Object resolvePath(Object root, String path) {
        if (path == null || path.isBlank()) {
            return root;
        }
        Object current = root;
        for (String segment : path.split("\\.")) {
            if (current instanceof Map<?, ?> map && map.containsKey(segment)) {
                current = map.get(segment);
            } else if (current instanceof List<?> list && segment.matches("\\d+")
                    && Integer.parseInt(segment) < list.size()) {
                current = list.get(Integer.parseInt(segment));
            } else {
                throw new CSVException(ErrorCode.RECORD_PATH_NOT_FOUND,
                        "Record path '" + path + "' not found at segment '" + segment + "'");
            }
        }
        return current;
    }

    private static List<Row> listOfMaps(Collection<?> items, Output errors) {
        List<Row> rows = new ArrayList<>();
        int index = 0;
        for (Object item : items) {
            if (item instanceof Map<?, ?> map) {
                rows.add(new Row(index, stringKeys(map)));
            } else {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a Map but found " + typeOf(item));
            }
            index++;
        }
        return rows;
    }

    private static List<Row> listOfLists(Collection<?> items, ExportOptions o, Output errors) {
        Iterator<?> it = items.iterator();
        List<String> header;
        if (o.isFirstRowIsHeader()) {
            if (!it.hasNext()) {
                return List.of();
            }
            if (!(it.next() instanceof Collection<?> names)) {
                throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                        "First row must be a list of header names");
            }
            if (!hasStableOrder(names)) {
                throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE, UNORDERED_SET);
            }
            header = names.stream().map(String::valueOf).toList();
        } else if (!o.getColumns().isEmpty()) {
            header = o.getColumns();
        } else {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "Rows have no header: set firstRowIsHeader=true or columns");
        }
        if (new HashSet<>(header).size() != header.size()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Duplicate header names: " + header);
        }
        List<Row> rows = new ArrayList<>();
        for (int index = 0; it.hasNext(); index++) {
            Object item = it.next();
            if (!(item instanceof Collection<?> values)) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a row of values but found " + typeOf(item));
            } else if (!hasStableOrder(values)) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE, UNORDERED_SET);
            } else if (values.size() != header.size()) {
                errors.reject(index, ErrorCode.ROW_WIDTH_MISMATCH, "has " + values.size()
                        + " values but the header has " + header.size());
            } else {
                Map<String, Object> row = new LinkedHashMap<>();
                Iterator<?> value = values.iterator();
                header.forEach(name -> row.put(name, value.next()));
                rows.add(new Row(index, row));
            }
        }
        return rows;
    }

    private static final String UNORDERED_SET = "row is a Set with no fixed order (for example "
            + "HashSet or Set.of), so values could land in the wrong columns; "
            + "use a List, LinkedHashSet or TreeSet";

    /** Lists, LinkedHashSet, TreeSet and EnumSet keep their order; HashSet and Set.of do not. */
    private static boolean hasStableOrder(Collection<?> values) {
        return !(values instanceof Set) || values.size() <= 1 || values instanceof LinkedHashSet
                || values instanceof SortedSet || values instanceof EnumSet;
    }

    private static List<Row> simpleList(Collection<?> items, ExportOptions o, Output errors) {
        List<Row> rows = new ArrayList<>();
        int index = 0;
        for (Object item : items) {
            if (item instanceof Map || item instanceof Collection) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a simple value but found " + typeOf(item));
            } else {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put(o.getValueColumn(), item);
                rows.add(new Row(index, row));
            }
            index++;
        }
        return rows;
    }

    private static List<Row> mapOfMaps(Map<?, ?> data, ExportOptions o, Output errors) {
        String keyColumn = o.getKeyColumn();
        List<Row> rows = new ArrayList<>();
        int index = 0;
        for (Map.Entry<?, ?> entry : data.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> inner)) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "value of '" + entry.getKey() + "' is not a Map");
            } else if (inner.containsKey(keyColumn)) {
                errors.reject(index, ErrorCode.INVALID_INPUT, "field '" + keyColumn
                        + "' clashes with keyColumn; choose another keyColumn");
            } else {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put(keyColumn, String.valueOf(entry.getKey()));
                row.putAll(stringKeys(inner));
                rows.add(new Row(index, row));
            }
            index++;
        }
        return rows;
    }

    /** Column layout: key = column, list item i = row i. Shorter lists give missing fields. */
    private static List<Row> mapOfLists(Map<?, ?> data) {
        Map<String, List<?>> columns = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : data.entrySet()) {
            if (!(entry.getValue() instanceof Collection<?> values)) {
                throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                        "value of '" + entry.getKey() + "' is not a List");
            }
            columns.put(String.valueOf(entry.getKey()), new ArrayList<>(values));
        }
        int rowCount = columns.values().stream().mapToInt(List::size).max().orElse(0);
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < rowCount; r++) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (Map.Entry<String, List<?>> column : columns.entrySet()) {
                if (r < column.getValue().size()) {
                    row.put(column.getKey(), column.getValue().get(r));
                }
            }
            rows.add(new Row(r, row));
        }
        return rows;
    }

    /** Simple Map as two columns: one row per entry. */
    private static List<Row> keyValue(Map<?, ?> data, ExportOptions o) {
        List<Row> rows = new ArrayList<>();
        int index = 0;
        for (Map.Entry<?, ?> entry : data.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(o.getKeyColumn(), String.valueOf(entry.getKey()));
            row.put(o.getValueColumn(), entry.getValue());
            rows.add(new Row(index++, row));
        }
        return rows;
    }

    // ================================================================== flatten and columns

    private static Map<String, Object> flatten(Map<String, Object> row, ExportOptions o) {
        Map<String, Object> flat = new LinkedHashMap<>();
        row.forEach((key, value) -> flattenInto(key, value, flat, o));
        return flat;
    }

    private static void flattenInto(String key, Object value, Map<String, Object> flat,
                                    ExportOptions o) {
        Object v = value instanceof Object[] array ? Arrays.asList(array) : value;
        if (v instanceof Map<?, ?> map) {
            map.forEach((k, child) -> flattenInto(key + o.getNestedSeparator() + k, child, flat, o));
        } else if (v instanceof Collection<?> items) {
            boolean simple = items.stream().noneMatch(x -> x instanceof Map
                    || x instanceof Collection || x instanceof Object[]);
            if (simple && o.getArrayMode() == ArrayMode.JOIN) {
                put(flat, key, items);                                   // joined when rendered
            } else {
                int i = 0;
                for (Object item : items) {
                    flattenInto(key + "[" + i++ + "]", item, flat, o);
                }
            }
        } else {
            put(flat, key, v);
        }
    }

    private static void put(Map<String, Object> flat, String key, Object value) {
        if (flat.containsKey(key)) {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "Two fields flatten to the same column '" + key + "'");
        }
        flat.put(key, value);
    }

    private static List<String> resolveColumns(List<Row> rows, ExportOptions o) {
        if (!o.getColumns().isEmpty()) {
            return o.getColumns();
        }
        Set<String> seen = new LinkedHashSet<>();
        rows.forEach(r -> seen.addAll(r.values().keySet()));
        return List.copyOf(seen);
    }

    // ================================================================== output

    /** Counts, renders and writes rows; also receives Excel rows as they are streamed. */
    private static final class Output implements ExcelReader.RowSink {
        private final ExportOptions o;
        private final Writer out;
        private final DateTimeFormatter dateFormat;
        private final List<ExportResult.RecordError> errors = new ArrayList<>();
        private CSVPrinter printer;
        private List<String> columns;
        private int input;
        private int written;

        Output(Writer out, ExportOptions o) {
            this.out = out;
            this.o = o;
            this.dateFormat = o.getDatePattern() == null ? null
                    : DateTimeFormatter.ofPattern(o.getDatePattern()).withZone(ZoneOffset.UTC);
        }

        /** Excel header row: explicit columns must exist in it. */
        @Override
        public void headers(List<String> names) {
            List<String> missing = o.getColumns().stream().filter(c -> !names.contains(c)).toList();
            if (!missing.isEmpty()) {
                throw new CSVException(ErrorCode.COLUMN_NOT_FOUND,
                        "Columns " + missing + " are not in the Excel header row " + names);
            }
            start(o.getColumns().isEmpty() ? names : o.getColumns());
        }

        void start(List<String> resolved) {
            if (resolved.size() > o.getMaxColumns()) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "Output would have "
                        + resolved.size() + " columns, more than maxColumns=" + o.getMaxColumns());
            }
            columns = resolved;
            try {
                printer = CSVUtils.createPrinter(out, null, o.getSettings());
                if (o.isWriteHeader() && !columns.isEmpty()) {
                    List<String> header = new ArrayList<>();
                    for (String column : columns) {
                        header.add(safe(o.getHeaders().getOrDefault(column, column)));
                    }
                    printer.printRecord(header);
                }
            } catch (IOException e) {
                throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write CSV header", e);
            }
        }

        @Override
        public void row(int index, Map<String, Object> values) {
            input++;
            List<String> cells = new ArrayList<>(columns.size());
            try {
                for (String column : columns) {
                    if (values.containsKey(column)) {
                        cells.add(render(values.get(column)));
                    } else if (o.getMissingField() == MissingField.FAIL) {
                        throw new CSVException(ErrorCode.MISSING_FIELD,
                                "missing field '" + column + "'");
                    } else {
                        cells.add("");
                    }
                }
            } catch (CSVException e) {
                addError(index, e.getCode(), e.getMessage());
                return;
            }
            try {
                printer.printRecord(cells);
                written++;
            } catch (IOException e) {
                throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write CSV row", e);
            }
        }

        @Override
        public void reject(int index, ErrorCode code, String message) {
            input++;
            addError(index, code, message);
        }

        private void addError(int index, ErrorCode code, String message) {
            if (o.getErrorMode() == ErrorMode.FAIL_FAST) {
                throw new CSVException(code, "Record " + index + ": " + message);
            }
            errors.add(new ExportResult.RecordError(index, code, message));
        }

        ExportResult finish() {
            if (printer == null) {
                start(o.getColumns());                                  // nothing to read
            }
            try {
                printer.flush();
            } catch (IOException e) {
                throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write CSV", e);
            }
            ExportResult result = new ExportResult(input, written, columns, List.copyOf(errors),
                    null);
            if (o.isStrictRowCount() && written + errors.size() != input) {
                throw new CSVException(ErrorCode.ROW_COUNT_MISMATCH,
                        "Row count mismatch: " + result.summary());
            }
            return result;
        }

        // -------------------------------------------------------------- rendering

        private String render(Object value) {
            return safe(text(value));
        }

        private String text(Object v) {
            if (v == null) return o.getSettings().getNullValue();
            if (v instanceof String s) return s;                         // 00123 stays 00123
            if (v instanceof BigDecimal d) return d.toPlainString();     // never 1E+10
            if (v instanceof Double d && Double.isFinite(d)) {
                return BigDecimal.valueOf(d).toPlainString();
            }
            if (v instanceof Float f && Float.isFinite(f)) {
                return new BigDecimal(f.toString()).toPlainString();
            }
            if (v instanceof Number || v instanceof Boolean || v instanceof Character) {
                return v.toString();
            }
            if (v instanceof Enum<?> e) return e.name();
            if (v instanceof java.sql.Date d) return format(d.toLocalDate());
            if (v instanceof java.sql.Time t) return format(t.toLocalTime());
            if (v instanceof java.util.Date d) return format(d.toInstant());
            if (v instanceof TemporalAccessor t) return format(t);
            if (v instanceof ExcelReader.CellError e) {
                throw new CSVException(ErrorCode.UNSUPPORTED_VALUE, "Excel error value " + e.code());
            }
            if (v instanceof Collection<?> items) return join(items);
            throw new CSVException(ErrorCode.UNSUPPORTED_VALUE, "Unsupported value type "
                    + v.getClass().getName() + ". POJOs are not supported; convert to a Map first");
        }

        private String join(Collection<?> items) {
            String separator = o.getArrayJoin();
            StringJoiner joined = new StringJoiner(separator);
            for (Object item : items) {
                String part = text(item);
                if (!separator.isEmpty() && part.contains(separator)) {
                    throw new CSVException(ErrorCode.UNSUPPORTED_VALUE, "Array value '" + part
                            + "' contains the separator '" + separator
                            + "'; use arrayMode INDEX or another arrayJoin");
                }
                joined.add(part);
            }
            return joined.toString();
        }

        private String format(TemporalAccessor t) {
            if (dateFormat == null) {
                return t.toString();                                     // ISO-8601
            }
            try {
                return dateFormat.format(t);
            } catch (DateTimeException e) {
                throw new CSVException(ErrorCode.UNSUPPORTED_VALUE,
                        "datePattern '" + o.getDatePattern() + "' cannot format " + t, e);
            }
        }

        /** OWASP CSV injection guard. Real numbers such as -20 are left alone. */
        private String safe(String s) {
            if (o.getInjectionMode() == InjectionMode.OFF || s.isEmpty()) {
                return s;
            }
            char first = s.charAt(0);
            boolean risky = first == '=' || first == '+' || first == '-' || first == '@'
                    || first == '\t' || first == '\r';
            if (!risky || NUMBER.matcher(s).matches()) {
                return s;
            }
            if (o.getInjectionMode() == InjectionMode.REJECT) {
                throw new CSVException(ErrorCode.UNSAFE_VALUE,
                        "Value starts with formula character '" + first + "'");
            }
            return "'" + s;
        }
    }

    // ================================================================== helpers

    private static Path requireFile(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new CSVException(ErrorCode.FILE_NOT_FOUND,
                    "Input file not found: " + file.toAbsolutePath());
        }
        return file;
    }

    private static String extension(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1);
        if (!Set.of("json", "xml", "xlsx", "xls").contains(ext)) {
            throw new CSVException(ErrorCode.UNSUPPORTED_INPUT, "Unsupported file type '." + ext
                    + "'. Supported: .json, .xml, .xlsx, .xls");
        }
        return ext;
    }

    private static Collection<?> asCollection(Object data, Shape shape) {
        if (data instanceof Collection<?> items) {
            return items;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                shape + " needs a List or Set, found " + typeOf(data));
    }

    private static Map<?, ?> asMap(Object data, Shape shape) {
        if (data instanceof Map<?, ?> map) {
            return map;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                shape + " needs a Map, found " + typeOf(data));
    }

    private static Map<String, Object> stringKeys(Map<?, ?> map) {
        Map<String, Object> out = new LinkedHashMap<>();
        map.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static String typeOf(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }
}
