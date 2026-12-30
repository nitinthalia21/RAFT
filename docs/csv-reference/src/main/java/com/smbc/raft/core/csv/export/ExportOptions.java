package com.smbc.raft.core.csv.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.CsvSettings;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every export setting with a safe default. Build in code or load from a JSON profile. */
@Value
@Builder(toBuilder = true)
@Jacksonized
public class ExportOptions {

    public enum Shape {
        AUTO, LIST_OF_MAPS, LIST_OF_LISTS, SIMPLE_LIST, MAP_OF_MAPS, MAP_OF_LISTS, SINGLE_ROW,
        KEY_VALUE
    }

    public enum ArrayMode { JOIN, INDEX }

    public enum MissingField { EMPTY, FAIL }

    public enum ErrorMode { FAIL_FAST, SKIP_AND_REPORT }

    public enum InjectionMode { ESCAPE, REJECT, OFF }

    /** PLAIN: $1,500.50 -> 1500.50 and 12.5% -> 0.125. DISPLAYED: text exactly as Excel shows. */
    public enum ExcelNumbers { PLAIN, DISPLAYED }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ---- output file
    @Builder.Default CsvSettings settings = CsvSettings.DEFAULT;
    @Builder.Default boolean overwrite = false;
    @Builder.Default boolean writeHeader = true;
    // ---- rows and columns
    @Builder.Default Shape shape = Shape.AUTO;
    @Builder.Default String recordPath = "";
    @Builder.Default List<String> columns = List.of();          // empty = discover
    @Builder.Default Map<String, String> headers = Map.of();    // column -> display name
    @Builder.Default boolean firstRowIsHeader = true;           // List of Lists, 2D arrays
    @Builder.Default String keyColumn = "key";                  // Map of Maps, KEY_VALUE
    @Builder.Default String valueColumn = "value";              // simple List/Set, KEY_VALUE
    @Builder.Default MissingField missingField = MissingField.EMPTY;
    @Builder.Default int maxColumns = 1_000;
    // ---- nested data
    @Builder.Default String nestedSeparator = ".";
    @Builder.Default ArrayMode arrayMode = ArrayMode.JOIN;
    @Builder.Default String arrayJoin = "|";
    // ---- XML
    @Builder.Default String attributePrefix = "@";
    @Builder.Default String textKey = "#text";
    @Builder.Default Set<String> forceList = Set.of();
    @Builder.Default int maxXmlDepth = 100;
    // ---- Excel
    String excelSheet;                                          // null = first sheet
    @Builder.Default int excelHeaderRow = 0;                    // 0-based
    @Builder.Default ExcelNumbers excelNumbers = ExcelNumbers.PLAIN;
    // ---- values
    String datePattern;                                         // null = ISO-8601
    // ---- errors and safety
    @Builder.Default ErrorMode errorMode = ErrorMode.FAIL_FAST;
    @Builder.Default boolean strictRowCount = true;
    @Builder.Default InjectionMode injectionMode = InjectionMode.ESCAPE;
    @Builder.Default int maxInputMegabytes = 100;               // .json / .xml are read in memory

    public static ExportOptions defaults() {
        return builder().build();
    }

    /** Loads a profile; unknown keys fail, so a typo is reported immediately. */
    public static ExportOptions fromJson(Path file) {
        try {
            return MAPPER.readValue(file.toFile(), ExportOptions.class);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "Invalid export options file " + file + ": " + e.getMessage(), e);
        }
    }
}
