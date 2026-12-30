"""
Generates docs/RAFT-Core-CSV-Conversion-Design.pdf
Run from repo root: python docs/generate_csv_conversion_design_pdf.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _raft_pdf_kit import PdfDoc, c  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "RAFT-Core-CSV-Conversion-Design.pdf")

doc = PdfDoc(
    OUT,
    "RAFT Core - Convert Collections, JSON and XML to CSV",
    "Simplified design &nbsp;|&nbsp; package com.smbc.raft.core.csv.convert &nbsp;|&nbsp; "
    "no POJO support &nbsp;|&nbsp; 03 Nov 2026",
    "RAFT Core - CSV Conversion Design",
)

# =====================================================================================
# 1. Scope
# =====================================================================================
doc.h1("1. What this delivers")
doc.p("One entry point converts in-memory collections, JSON and XML into a CSV file or a CSV string. Every "
      "input is first turned into plain Maps and Lists. One pipeline then handles all of them, so each "
      "rule, such as number formatting or injection protection, exists once.")
doc.table([
    ["In scope", "Out of scope (by decision)"],
    ["List of Maps, List of Lists, Map of Lists, Map of Maps, simple List or Set, single Map",
     "POJOs and Java beans. They are rejected with a clear error. Convert to a Map first."],
    [".json file, JSON string, .xml file, XML string",
     "Exploding arrays into extra rows. Arrays become joined or indexed columns, so the row count "
     "always matches the input."],
    ["Headers, column order, missing fields, record path",
     "Streaming very large files. Input is parsed in memory, which suits test data up to tens of MB."],
    ["Nested objects, arrays, repeating XML tags, XML attributes", "Excel, YAML and other formats. "
     "They can be added later as a new parser, see section 8."],
    ["Delimiter, quoting, encoding, line endings, null value, BOM", ""],
    ["Leading zeros, numbers, dates unchanged. Row count check.", ""],
    ["Fail-fast or skip-and-report errors, with error codes", ""],
    ["Secure XML parsing, CSV injection protection, safe atomic file write", ""],
], [255, 255])

doc.h2("Simplest shape of the solution")
doc.bullets([
    "<b>Three public classes for callers.</b> They are " + c("CsvConverter") + " to run a conversion, " +
    c("CsvInput") + " to describe the input, and " + c("ConvertOptions") + " for every setting.",
    "<b>Five small internal classes.</b> Two parsers turn JSON and XML into Maps and Lists. " +
    c("RowBuilder") + " turns any supported shape into rows. " + c("RowFlattener") + " flattens nested "
    "data, and " + c("ValueRenderer") + " turns each value into text.",
    "<b>Reused, not rebuilt.</b> " + c("CsvSettings") + ", " + c("CsvFormats") + ", " +
    c("SafeFileWriter") + ", " + c("ErrorCode") + " and " + c("CSVException") + " come from the CSV PR "
    "review, Appendix A. The existing " + c("CSVManager") + " and this converter share one format and "
    "one safe-write implementation.",
    "<b>Dependencies.</b> No new library is needed. Jackson databind, Lombok, commons-io and slf4j are already in the pom. "
    "commons-csv is added by the CSV PR. XML uses the JDK StAX parser. commons-io must be raised to "
    "2.20.0 for commons-csv 1.14.x, see PR comment CSV-24.",
    "<b>Verified.</b> All code in section 6 was compiled with Java 17. Every example in section 2 was run "
    "and produced exactly the output shown. The checks also covered XXE rejection, POJO rejection, "
    "duplicate JSON keys, skip mode counts and overwrite refusal.",
])

# =====================================================================================
# 2. Supported inputs with examples
# =====================================================================================
doc.page_break()
doc.h1("2. Supported inputs and how each becomes rows")
doc.p("With " + c("shape = AUTO") + ", the default, the shape is detected from the data. It can also be "
      "set explicitly when the data is ambiguous.")
doc.table([
    ["Input", "Detected when", "Row rule", "Columns"],
    ["List of Maps", "Collection whose first non-null item is a Map", "One Map = one row",
     "Union of keys in first-seen order, or " + c("columns")],
    ["List of Lists", "Collection whose first item is a List", "One inner List = one row",
     "First inner List is the header (" + c("firstRowIsHeader") + "), otherwise " + c("columns")],
    ["Simple List / Set", "Collection of plain values", "One value = one row",
     "One column named " + c("singleColumnName") + " (default " + c("value") + ")"],
    ["Map of Maps", "Map whose values are all Maps", "One entry = one row",
     "Map key in " + c("keyColumn") + " (default " + c("key") + "), then inner keys"],
    ["Map of Lists", "Map whose values are all Lists", "Item i of every list = row i",
     "Map keys are the columns. Shorter lists give missing fields."],
    ["Single Map", "Any other Map", "Exactly one row", "Keys, flattened"],
    ["JSON file / string", "Parsed to Maps and Lists first", "Same rules as above", "Same rules as above"],
    ["XML file / string", "Parsed to Maps and Lists first", "Same rules as above",
     "Attributes " + c("@name") + ", element text " + c("#text")],
], [82, 135, 105, 188])
doc.note("Order matters for CSV. Pass a " + c("LinkedHashMap") + ", " + c("LinkedHashSet") + " or " +
         c("TreeSet") + " when column or row order must be stable. A plain " + c("HashMap") + " or " +
         c("HashSet") + " has no defined order, so set " + c("columns") + " explicitly in that case.")

doc.h2("Examples")
doc.p("<b>List of Maps.</b> The second record has no " + c("amount") + ", so its cell is empty. Leading "
      "zeros and decimals are kept.")
doc.code(r"""
Input : [ {id:"00123", amount:1500.50, ccy:"USD"}, {id:"00456", ccy:"EUR"} ]
Output: id,amount,ccy
        00123,1500.50,USD
        00456,,EUR
""")
doc.p("<b>List of Lists.</b> The first list is the header. A negative number is not treated as a formula.")
doc.code(r"""
Input : [ ["id","amount"], ["00123","1500.50"], ["00456","-20"] ]
Output: id,amount
        00123,1500.50
        00456,-20
""")
doc.p("<b>Map of Lists.</b> Each key is a column, and item i of each list belongs to row i.")
doc.code(r"""
Input : { id:["00123","00456"], ccy:["USD","EUR"] }
Output: id,ccy
        00123,USD
        00456,EUR
""")
doc.p("<b>Map of Maps.</b> The outer key goes into the " + c("keyColumn") + ".")
doc.code(r"""
Input : { T1:{ccy:"USD", amount:10}, T2:{ccy:"EUR", amount:20} }
Output: key,ccy,amount
        T1,USD,10
        T2,EUR,20
""")
doc.p("<b>Simple List or Set.</b>")
doc.code(r"""
Input : ["00123", "00456"]          (List or LinkedHashSet)
Output: value
        00123
        00456
""")
doc.p("<b>Nested JSON with a record path.</b> With " + c("recordPath = \"data.trades\"") + ", nested objects "
      "are flattened with dots. Arrays of objects are indexed, and arrays of simple values are joined with "
      + c("|") + ".")
doc.code(r"""
Input : {"data":{"trades":[
          {"id":"00123","party":{"lei":"5493001"},"tags":["fx","spot"],
           "legs":[{"ccy":"USD"},{"ccy":"EUR"}]} ]}}
Output: id,party.lei,tags,legs[0].ccy,legs[1].ccy
        00123,5493001,fx|spot,USD,EUR
""")
doc.p("<b>XML with attributes and repeating tags.</b> The record path starts below the root element, so "
      "here it is " + c("\"Trade\"") + ". Headers are renamed with the " + c("headers") + " option.")
doc.code(r"""
<Trades>
  <Trade id="T1" book="FX1"><Amount ccy="USD">1500.50</Amount><Leg>A</Leg><Leg>B</Leg></Trade>
  <Trade id="T2" book="FX2"><Amount ccy="EUR">0020</Amount><Leg>C</Leg></Trade>
</Trades>

recordPath = "Trade"
columns    = ["@id", "@book", "Amount.@ccy", "Amount.#text", "Leg"]
headers    = {"@id":"TradeId", "@book":"Book", "Amount.@ccy":"Ccy", "Amount.#text":"Amount"}

Output: TradeId,Book,Ccy,Amount,Leg
        T1,FX1,USD,1500.50,A|B
        T2,FX2,EUR,0020,C
""")
doc.note("A single " + c("<Trade>") + " still works. The record path then points at one Map, which becomes "
         "one row. Use " + c("forceList") + " when a repeating element that contains child elements "
         "sometimes appears only once. It keeps the column names stable, for example " + c("Leg[0].ccy") +
         " instead of " + c("Leg.ccy") + ".")

# =====================================================================================
# 3. Design
# =====================================================================================
doc.page_break()
doc.h1("3. Design")
doc.code(r"""
CsvInput ---> InputParser (JSON or XML; skipped for Java collections)
                  |  plain Maps / Lists / values
                  v
              RowBuilder      record path + shape rules       -> rows of Map<String,Object>
                  v
              RowFlattener    nested Maps -> a.b, arrays -> join or [i]
                  v
              columns         explicit list, or union in first-seen order
                  v
              ValueRenderer   null, numbers, dates, injection guard -> String
                  v
              CSVPrinter (CsvFormats) -> Writer / SafeFileWriter -> ConversionResult
""")
doc.table([
    ["Class", "Visibility", "Responsibility", "Status"],
    [c("CsvConverter"), "public", "Facade. Runs the pipeline. Holds the parser registry.", "New"],
    [c("CsvInput"), "public", "Describes the input: collection, JSON or XML, file or string.", "New"],
    [c("ConvertOptions"), "public", "Every setting, with defaults. Built in code or loaded from JSON.",
     "New"],
    [c("ConversionResult"), "public", "Counts, columns, skipped records, output path.", "New"],
    [c("RecordError"), "public", "One skipped record: index, error code, message.", "New"],
    [c("InputParser"), "public", "Interface: text or file to Maps and Lists. The extension point.", "New"],
    [c("JsonInputParser"), "public", "Jackson, with exact decimals and duplicate-key detection.", "New"],
    [c("XmlInputParser"), "public", "Secure StAX. Attributes, text, repeating tags.", "New"],
    [c("RowBuilder"), "package", "Record path and the six shape rules.", "New"],
    [c("RowFlattener"), "package", "Nested Maps and arrays to flat keys.", "New"],
    [c("ValueRenderer"), "package", "Value to text, plus the CSV injection guard.", "New"],
    [c("ErrorSink"), "package","Fail-fast or collect errors.", "New"],
    [c("SourceRecord"), "package", "A row with its input index.", "New"],
    [c("CsvSettings") + ", " + c("CsvFormats") + ", " + c("SafeFileWriter") + ", " + c("ErrorCode") +
     ", " + c("CSVException"), "public", "Format, safe write, error codes.", "Reused from PR review"],
], [150, 52, 238, 70])

doc.h2("Design principles applied")
doc.bullets([
    "<b>Reuse.</b> All inputs meet in one Maps-and-Lists model, so flattening, rendering, injection "
    "protection and writing are written once. Format and safe write are shared with " + c("CSVManager") +
    ".",
    "<b>Loose coupling.</b> The pipeline talks only to the " + c("InputParser") + " interface and to "
    + c("ConvertOptions") + ". The parsers know nothing about CSV, and the writer knows nothing about "
    "JSON or XML.",
    "<b>Extensibility.</b> A new input format is one new " + c("InputParser") + " registered with " +
    c("withParser") + ". A new input shape is one new case in " + c("RowBuilder") + ".",
    "<b>No hardcoding.</b> Every behaviour, including delimiter, header names, null text, separators and "
    "error mode, is a field in " + c("ConvertOptions") + " with a documented default. Profiles can be "
    "stored as JSON files next to the feature files.",
    "<b>Easy to maintain.</b> Each class has one job and is short. Errors carry an " + c("ErrorCode") +
    ", so tests assert on codes, not message text.",
])

# =====================================================================================
# 4. Options
# =====================================================================================
doc.page_break()
doc.h1("4. Options reference")
doc.table([
    ["Option", "Default", "Purpose"],
    [c("settings"), "CsvSettings.DEFAULT", "Delimiter, quote, line ending, encoding, null text, BOM"],
    [c("recordPath"), "\"\" (root)", "Dot path to the records, for example " + c("data.trades") +
     ". For XML it starts below the root element. A number selects a list item."],
    [c("shape"), "AUTO", "Force a shape when detection is ambiguous: LIST_OF_MAPS, LIST_OF_LISTS, "
     "SIMPLE_LIST, MAP_OF_MAPS, MAP_OF_LISTS, SINGLE_RECORD"],
    [c("columns"), "[] (discover)", "Column selection and order. Use flattened names such as "
     + c("party.lei") + "."],
    [c("headers"), "{}", "Display name per column, for example " + c("{\"@id\":\"TradeId\"}")],
    [c("writeHeader"), "true", "Write the header line"],
    [c("firstRowIsHeader"), "true", "List of Lists: the first inner list holds the header names"],
    [c("singleColumnName"), "\"value\"", "Header for a simple List or Set"],
    [c("keyColumn"), "\"key\"", "Column that receives the outer key of a Map of Maps"],
    [c("missingField"), "EMPTY", "EMPTY writes an empty cell. FAIL rejects the record."],
    [c("nestedSeparator"), "\".\"", "Joins nested keys: " + c("party.lei")],
    [c("arrayMode"), "JOIN", "JOIN puts simple arrays in one cell. INDEX gives " + c("tags[0]") +
     ", " + c("tags[1]") + ". Arrays of objects are always indexed."],
    [c("arrayJoin"), "\"|\"", "Separator for JOIN"],
    [c("attributePrefix"), "\"@\"", "XML attribute key prefix"],
    [c("textKey"), "\"#text\"", "XML text of an element that also has attributes or children"],
    [c("forceList"), "[]", "XML element names that are always treated as repeating"],
    [c("datePattern"), "null (ISO-8601)", "Pattern for java.time and java.util.Date values. "
     "Instants are formatted in UTC."],
    [c("errorMode"), "FAIL_FAST", "FAIL_FAST stops at the first bad record. SKIP_AND_REPORT skips it "
     "and lists it in the result."],
    [c("strictRowCount"), "true", "Fail if input records do not equal written plus skipped"],
    [c("injectionMode"), "ESCAPE", "ESCAPE prefixes " + c("'") + ". REJECT fails the record. OFF "
     "disables the guard."],
    [c("overwrite"), "false", "Refuse to replace an existing output file"],
], [95, 85, 330])

doc.h2("Example profile file")
doc.p("Profiles keep test code free of settings. Load one with " +
      c("ConvertOptions.fromJson(path)") + ". Unknown keys fail, so a typo is reported immediately.")
doc.filepath("src/test/resources/csv-profiles/trades-xml.json")
doc.code(r"""
{
  "recordPath": "Trade",
  "columns": ["@id", "@book", "Amount.@ccy", "Amount.#text", "Leg"],
  "headers": {"@id": "TradeId", "@book": "Book", "Amount.@ccy": "Ccy", "Amount.#text": "Amount"},
  "arrayMode": "JOIN",
  "arrayJoin": "|",
  "missingField": "EMPTY",
  "errorMode": "SKIP_AND_REPORT",
  "injectionMode": "ESCAPE",
  "overwrite": true,
  "settings": {"delimiter": ",", "lineEnding": "LF", "encoding": "UTF-8", "nullValue": ""}
}
""")

# =====================================================================================
# 5. Requirement coverage
# =====================================================================================
doc.h1("5. Requirement coverage")
doc.table([
    ["Requirement", "How it is met"],
    ["Input: collections, .json, .xml, strings",
     c("CsvInput.of(...)") + " accepts only " + c("Collection") + " or " + c("Map") + ". A POJO is "
     "therefore a compile error, and a POJO nested inside a Map gives UNSUPPORTED_VALUE. "
     + c("jsonFile") + ", " + c("jsonString") + ", " + c("xmlFile") + " and " + c("xmlString") +
     " cover the rest."],
    ["Headers, column order", c("columns") + " fixes the order. " + c("headers") + " renames. "
     "Otherwise the order is first-seen."],
    ["Missing fields", c("missingField") + " is EMPTY or FAIL. A null value is written as " +
     c("nullValue") + ", so missing and null can be told apart."],
    ["Record path", c("recordPath") + " uses one syntax for JSON and XML. A wrong path gives "
     "RECORD_PATH_NOT_FOUND and names the failing segment."],
    ["Nested objects", "Flattened to " + c("a.b.c") + " with a configurable separator."],
    ["Arrays and repeating tags", "Simple arrays are joined or indexed. Arrays of objects are indexed. "
     "Repeating XML tags become lists, and " + c("forceList") + " handles the single-occurrence case."],
    ["XML attributes", c("@name") + " keys next to child elements. Text goes in " + c("#text") +
     " when an element also has attributes."],
    ["Delimiter, escaping, encoding, line endings, null", c("CsvSettings") + " feeds " +
     c("CsvFormats") + ". commons-csv quotes values containing the delimiter, quotes or newlines."],
    ["Leading zeros", "Strings are never parsed. JSON " + c("\"00123\"") + " and XML " + c("00123") +
     " stay text."],
    ["Numbers", "JSON decimals are read as " + c("BigDecimal") + ", so " + c("1500.50") + " keeps "
     "its trailing zero. Doubles and BigDecimals are written with " + c("toPlainString()") +
     ", so there is no " + c("1.0E10") + "."],
    ["Dates", "Date strings in JSON and XML are passed through untouched. java.time and java.util.Date "
     "values use ISO-8601 or " + c("datePattern") + "."],
    ["Row count match", "No row explosion. " + c("ConversionResult") + " reports input, written and "
     "skipped. " + c("strictRowCount") + " fails on any difference."],
    ["Clear errors", "Every error has an " + c("ErrorCode") + ", the record index, and the file, "
     "line or path where known."],
    ["Fail or skip mode", c("errorMode") + " is FAIL_FAST or SKIP_AND_REPORT. Skipped records are listed "
     "in the result."],
    ["Safe XML parsing", "DTDs and external entities are disabled, which blocks XXE and entity-expansion "
     "attacks."],
    ["CSV injection", "Cells starting with " + c("= + - @") + ", tab or CR are prefixed with " + c("'") +
     ". Real numbers such as " + c("-20") + " are left alone. Headers are guarded too."],
    ["Safe file write", "Unique temp file in the target folder, then atomic move. " + c("overwrite") +
     " is false by default and parent folders are created. The original is untouched on any failure."],
], [130, 380])
doc.note("Injection guard and data accuracy pull in opposite directions. Keep " + c("ESCAPE") + " for files "
         "people open in Excel. Use " + c("OFF") + " for machine-to-machine files, such as DiffCLI "
         "inputs, where the bytes must match the source exactly.")

# =====================================================================================
# 6. Code
# =====================================================================================
doc.page_break()
doc.h1("6. Implementation")
doc.p("All classes are in " + c("com.smbc.raft.core.csv.convert") + " unless stated otherwise. The code "
      "targets Java 17, as set in the pom.")

doc.filepath("CsvInput.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;

/** What to convert. Only Collections, Maps, JSON and XML are accepted (no POJOs). */
public record CsvInput(Type type, Object payload) {

    public enum Type { COLLECTION, JSON_FILE, JSON_STRING, XML_FILE, XML_STRING }

    public CsvInput {
        Objects.requireNonNull(type, "type must not be null");
        if (payload == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Input must not be null");
        }
    }

    public static CsvInput of(Collection<?> data) { return new CsvInput(Type.COLLECTION, data); }
    public static CsvInput of(Map<?, ?> data)     { return new CsvInput(Type.COLLECTION, data); }
    public static CsvInput jsonFile(Path file)    { return new CsvInput(Type.JSON_FILE, file); }
    public static CsvInput jsonString(String json) { return new CsvInput(Type.JSON_STRING, json); }
    public static CsvInput xmlFile(Path file)     { return new CsvInput(Type.XML_FILE, file); }
    public static CsvInput xmlString(String xml)  { return new CsvInput(Type.XML_STRING, xml); }
}
""")

doc.filepath("ConvertOptions.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CsvSettings;
import com.smbc.raft.core.csv.ErrorCode;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every conversion setting, with defaults. Immutable; build in code or load from JSON. */
@Value
@Builder(toBuilder = true)
@Jacksonized
public class ConvertOptions {

    public enum DataShape {
        AUTO, LIST_OF_MAPS, LIST_OF_LISTS, SIMPLE_LIST, MAP_OF_MAPS, MAP_OF_LISTS, SINGLE_RECORD
    }
    public enum ArrayMode { JOIN, INDEX }
    public enum MissingField { EMPTY, FAIL }
    public enum ErrorMode { FAIL_FAST, SKIP_AND_REPORT }
    public enum InjectionMode { ESCAPE, REJECT, OFF }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // format
    @Builder.Default CsvSettings settings = CsvSettings.DEFAULT;
    // rows and columns
    @Builder.Default String recordPath = "";
    @Builder.Default DataShape shape = DataShape.AUTO;
    @Builder.Default List<String> columns = List.of();
    @Builder.Default Map<String, String> headers = Map.of();
    @Builder.Default boolean writeHeader = true;
    @Builder.Default boolean firstRowIsHeader = true;
    @Builder.Default String singleColumnName = "value";
    @Builder.Default String keyColumn = "key";
    @Builder.Default MissingField missingField = MissingField.EMPTY;
    // nested data
    @Builder.Default String nestedSeparator = ".";
    @Builder.Default ArrayMode arrayMode = ArrayMode.JOIN;
    @Builder.Default String arrayJoin = "|";
    @Builder.Default String attributePrefix = "@";
    @Builder.Default String textKey = "#text";
    @Builder.Default Set<String> forceList = Set.of();
    // values
    String datePattern;                                   // null = ISO-8601
    // errors and safety
    @Builder.Default ErrorMode errorMode = ErrorMode.FAIL_FAST;
    @Builder.Default boolean strictRowCount = true;
    @Builder.Default InjectionMode injectionMode = InjectionMode.ESCAPE;
    @Builder.Default boolean overwrite = false;

    public static ConvertOptions defaults() {
        return builder().build();
    }

    /** Loads a profile; unknown keys fail so typos are caught. */
    public static ConvertOptions fromJson(Path file) {
        try {
            return MAPPER.readValue(file.toFile(), ConvertOptions.class);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "Invalid CSV options file " + file + ": " + e.getMessage(), e);
        }
    }
}
""")

doc.filepath("InputParser.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;

import java.nio.file.Files;
import java.nio.file.Path;

/** Extension point: turns a file or string into plain Maps, Lists and simple values. */
public interface InputParser {

    Object parse(CsvInput input, ConvertOptions options);

    static Path requireFile(Object payload) {
        Path file = (Path) payload;
        if (!Files.isRegularFile(file)) {
            throw new CSVException(ErrorCode.FILE_NOT_FOUND,
                    "Input file not found: " + file.toAbsolutePath());
        }
        return file;
    }

    static String requireText(Object payload) {
        String text = (String) payload;
        if (text.isBlank()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Input string is empty");
        }
        return text;
    }
}
""")

doc.filepath("JsonInputParser.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class JsonInputParser implements InputParser {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)  // 1500.50 stays 1500.50
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)      // duplicate keys = error
            .build();

    @Override
    public Object parse(CsvInput input, ConvertOptions options) {
        try {
            if (input.type() == CsvInput.Type.JSON_FILE) {
                Path file = InputParser.requireFile(input.payload());
                try (InputStream in = Files.newInputStream(file)) {   // encoding auto-detected
                    return MAPPER.readValue(in, Object.class);
                }
            }
            return MAPPER.readValue(InputParser.requireText(input.payload()), Object.class);
        } catch (JsonProcessingException e) {
            throw new CSVException(ErrorCode.PARSE_ERROR,
                    "Invalid JSON" + where(e.getLocation()) + ": " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Cannot read JSON input", e);
        }
    }

    private static String where(JsonLocation location) {
        return location == null ? ""
                : " at line " + location.getLineNr() + ", column " + location.getColumnNr();
    }
}
""")

doc.filepath("XmlInputParser.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * XML to Maps and Lists. Returns the CONTENT of the root element, so record paths start below it.
 * Attributes -> "@name", repeated child elements -> List, text with attributes/children -> "#text".
 */
public final class XmlInputParser implements InputParser {

    private static final XMLInputFactory FACTORY = secureFactory();

    private static XMLInputFactory secureFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);                 // blocks XXE
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        return factory;
    }

    @Override
    public Object parse(CsvInput input, ConvertOptions options) {
        try {
            if (input.type() == CsvInput.Type.XML_FILE) {
                // InputStream, so the parser honours the encoding in the XML declaration
                try (InputStream in = Files.newInputStream(InputParser.requireFile(input.payload()))) {
                    return readRoot(FACTORY.createXMLStreamReader(in), options);
                }
            }
            String xml = InputParser.requireText(input.payload());
            return readRoot(FACTORY.createXMLStreamReader(new StringReader(xml)), options);
        } catch (XMLStreamException e) {
            String where = e.getLocation() == null ? ""
                    : " at line " + e.getLocation().getLineNumber();
            throw new CSVException(ErrorCode.PARSE_ERROR, "Invalid XML" + where + ": "
                    + e.getMessage(), e);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Cannot read XML input", e);
        }
    }

    private Object readRoot(XMLStreamReader xml, ConvertOptions o) throws XMLStreamException {
        try {
            while (xml.hasNext()) {
                if (xml.next() == XMLStreamConstants.START_ELEMENT) {
                    return readElement(xml, o);
                }
            }
            throw new CSVException(ErrorCode.PARSE_ERROR, "XML has no root element");
        } finally {
            xml.close();
        }
    }

    /** Cursor is on START_ELEMENT; returns a String (leaf) or a Map; ends on END_ELEMENT. */
    private Object readElement(XMLStreamReader xml, ConvertOptions o) throws XMLStreamException {
        Map<String, Object> node = new LinkedHashMap<>();
        for (int i = 0; i < xml.getAttributeCount(); i++) {
            node.put(o.getAttributePrefix() + xml.getAttributeLocalName(i), xml.getAttributeValue(i));
        }
        StringBuilder text = new StringBuilder();
        while (true) {
            int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                String name = xml.getLocalName();
                addChild(node, name, readElement(xml, o), o);
            } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                text.append(xml.getText());
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                break;
            }
        }
        if (node.isEmpty()) {
            return text.toString();                    // leaf text kept exactly, e.g. "00123"
        }
        if (!text.toString().isBlank()) {
            node.put(o.getTextKey(), text.toString().trim());
        }
        return node;
    }

    @SuppressWarnings("unchecked")
    private static void addChild(Map<String, Object> node, String name, Object child,
                                 ConvertOptions o) {
        Object existing = node.get(name);
        if (existing == null) {
            node.put(name, o.getForceList().contains(name) ? new ArrayList<>(List.of(child)) : child);
        } else if (existing instanceof List) {          // only this class creates Lists here
            ((List<Object>) existing).add(child);
        } else {
            List<Object> repeated = new ArrayList<>();
            repeated.add(existing);
            repeated.add(child);
            node.put(name, repeated);
        }
    }
}
""")

doc.filepath("SourceRecord.java, RecordError.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

/** One row before rendering, with the index of the record in the input. */
record SourceRecord(int index, java.util.Map<String, Object> values) { }

// ---- separate file ----
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.ErrorCode;

public record RecordError(int index, ErrorCode code, String message) { }
""")

doc.filepath("ErrorSink.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;
import com.smbc.raft.core.csv.convert.ConvertOptions.ErrorMode;

import java.util.ArrayList;
import java.util.List;

/** FAIL_FAST throws on the first bad record; SKIP_AND_REPORT collects it. */
final class ErrorSink {

    private final ErrorMode mode;
    private final List<RecordError> errors = new ArrayList<>();

    ErrorSink(ErrorMode mode) {
        this.mode = mode;
    }

    void reject(int index, ErrorCode code, String message) {
        if (mode == ErrorMode.FAIL_FAST) {
            throw new CSVException(code, "Record " + index + ": " + message);
        }
        errors.add(new RecordError(index, code, message));
    }

    int count() {
        return errors.size();
    }

    List<RecordError> errors() {
        return List.copyOf(errors);
    }
}
""")

doc.filepath("RowBuilder.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;
import com.smbc.raft.core.csv.convert.ConvertOptions.DataShape;

import java.util.*;

/** Record path + shape rules: any supported input -> rows of Map<String,Object>. */
final class RowBuilder {

    List<SourceRecord> build(Object root, ConvertOptions o, ErrorSink errors) {
        Object data = resolvePath(root, o.getRecordPath());
        DataShape shape = o.getShape() == DataShape.AUTO ? detect(data) : o.getShape();
        return switch (shape) {
            case LIST_OF_MAPS -> listOfMaps(asCollection(data, shape), errors);
            case LIST_OF_LISTS -> listOfLists(asCollection(data, shape), o, errors);
            case SIMPLE_LIST -> simpleList(asCollection(data, shape), o, errors);
            case MAP_OF_MAPS -> mapOfMaps(asMap(data, shape), o, errors);
            case MAP_OF_LISTS -> mapOfLists(asMap(data, shape));
            case SINGLE_RECORD -> List.of(new SourceRecord(0, stringKeys(asMap(data, shape))));
            case AUTO -> throw new IllegalStateException("AUTO is resolved above");
        };
    }

    static DataShape detect(Object data) {
        if (data instanceof Collection<?> items) {
            Object first = items.stream().filter(Objects::nonNull).findFirst().orElse(null);
            if (first instanceof Map) {
                return DataShape.LIST_OF_MAPS;
            }
            return first instanceof Collection ? DataShape.LIST_OF_LISTS : DataShape.SIMPLE_LIST;
        }
        if (data instanceof Map<?, ?> map) {
            if (!map.isEmpty() && map.values().stream().allMatch(v -> v instanceof Map)) {
                return DataShape.MAP_OF_MAPS;
            }
            if (!map.isEmpty() && map.values().stream().allMatch(v -> v instanceof Collection)) {
                return DataShape.MAP_OF_LISTS;
            }
            return DataShape.SINGLE_RECORD;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE, "Unsupported input " + typeOf(data)
                + ". Supported: List/Set of Maps, Lists or values; Map of Maps; Map of Lists; Map");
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

    private List<SourceRecord> listOfMaps(Collection<?> items, ErrorSink errors) {
        List<SourceRecord> rows = new ArrayList<>();
        int index = 0;
        for (Object item : items) {
            if (item instanceof Map<?, ?> map) {
                rows.add(new SourceRecord(index, stringKeys(map)));
            } else {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a Map but found " + typeOf(item));
            }
            index++;
        }
        return rows;
    }

    private List<SourceRecord> listOfLists(Collection<?> items, ConvertOptions o,
                                           ErrorSink errors) {
        Iterator<?> it = items.iterator();
        List<String> header;
        if (o.isFirstRowIsHeader()) {
            if (!it.hasNext()) {
                return List.of();
            }
            if (!(it.next() instanceof Collection<?> names)) {
                throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                        "First row must be a List of header names");
            }
            header = names.stream().map(String::valueOf).toList();
        } else if (!o.getColumns().isEmpty()) {
            header = o.getColumns();
        } else {
            throw new CSVException(ErrorCode.INVALID_INPUT,
                    "List of Lists has no header: set firstRowIsHeader=true or columns");
        }
        if (new HashSet<>(header).size() != header.size()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Duplicate header names: " + header);
        }
        List<SourceRecord> rows = new ArrayList<>();
        for (int index = 0; it.hasNext(); index++) {
            Object item = it.next();
            if (!(item instanceof Collection<?> values)) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a List but found " + typeOf(item));
            } else if (values.size() != header.size()) {
                errors.reject(index, ErrorCode.ROW_WIDTH_MISMATCH, "has " + values.size()
                        + " values but the header has " + header.size());
            } else {
                Map<String, Object> row = new LinkedHashMap<>();
                Iterator<?> value = values.iterator();
                header.forEach(name -> row.put(name, value.next()));
                rows.add(new SourceRecord(index, row));
            }
        }
        return rows;
    }

    private List<SourceRecord> simpleList(Collection<?> items, ConvertOptions o,
                                          ErrorSink errors) {
        List<SourceRecord> rows = new ArrayList<>();
        int index = 0;
        for (Object item : items) {
            if (item instanceof Map || item instanceof Collection) {
                errors.reject(index, ErrorCode.UNSUPPORTED_SHAPE,
                        "expected a simple value but found " + typeOf(item));
            } else {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put(o.getSingleColumnName(), item);
                rows.add(new SourceRecord(index, row));
            }
            index++;
        }
        return rows;
    }

    private List<SourceRecord> mapOfMaps(Map<?, ?> data, ConvertOptions o, ErrorSink errors) {
        String keyColumn = o.getKeyColumn();
        List<SourceRecord> rows = new ArrayList<>();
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
                rows.add(new SourceRecord(index, row));
            }
            index++;
        }
        return rows;
    }

    /** Column layout: key = column, list item i = row i. Shorter lists give missing fields. */
    private List<SourceRecord> mapOfLists(Map<?, ?> data) {
        Map<String, List<?>> columns = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : data.entrySet()) {
            if (!(entry.getValue() instanceof Collection<?> values)) {
                throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE,
                        "value of '" + entry.getKey() + "' is not a List");
            }
            columns.put(String.valueOf(entry.getKey()), new ArrayList<>(values));
        }
        int rowCount = columns.values().stream().mapToInt(List::size).max().orElse(0);
        List<SourceRecord> rows = new ArrayList<>();
        for (int r = 0; r < rowCount; r++) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (Map.Entry<String, List<?>> column : columns.entrySet()) {
                if (r < column.getValue().size()) {
                    row.put(column.getKey(), column.getValue().get(r));
                }
            }
            rows.add(new SourceRecord(r, row));
        }
        return rows;
    }

    private static Collection<?> asCollection(Object data, DataShape shape) {
        if (data instanceof Collection<?> items) {
            return items;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE, shape + " needs a List or Set, found "
                + typeOf(data));
    }

    private static Map<?, ?> asMap(Object data, DataShape shape) {
        if (data instanceof Map<?, ?> map) {
            return map;
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_SHAPE, shape + " needs a Map, found "
                + typeOf(data));
    }

    static Map<String, Object> stringKeys(Map<?, ?> map) {
        Map<String, Object> out = new LinkedHashMap<>();
        map.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    static String typeOf(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }
}
""")

doc.filepath("RowFlattener.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.convert.ConvertOptions.ArrayMode;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** party:{lei:x} -> party.lei ; tags:[a,b] -> "a|b" (JOIN) or tags[0], tags[1] (INDEX). */
final class RowFlattener {

    Map<String, Object> flatten(Map<String, Object> row, ConvertOptions o) {
        Map<String, Object> flat = new LinkedHashMap<>();
        row.forEach((key, value) -> add(key, value, flat, o));
        return flat;
    }

    private void add(String key, Object value, Map<String, Object> flat, ConvertOptions o) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((k, v) -> add(key + o.getNestedSeparator() + k, v, flat, o));
        } else if (value instanceof Collection<?> items) {
            boolean simple = items.stream().noneMatch(x -> x instanceof Map || x instanceof Collection);
            if (simple && o.getArrayMode() == ArrayMode.JOIN) {
                flat.put(key, items);                         // joined by ValueRenderer
            } else {
                int i = 0;
                for (Object item : items) {
                    add(key + "[" + i++ + "]", item, flat, o);
                }
            }
        } else {
            flat.put(key, value);
        }
    }
}
""")

doc.filepath("ValueRenderer.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;
import com.smbc.raft.core.csv.convert.ConvertOptions.InjectionMode;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.Collection;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Value -> CSV text without changing its meaning, then the CSV injection guard. */
final class ValueRenderer {

    private static final Pattern NUMBER = Pattern.compile("[+-]?\\d+(\\.\\d+)?([eE][+-]?\\d+)?");

    private final ConvertOptions o;
    private final DateTimeFormatter dateFormat;

    ValueRenderer(ConvertOptions o) {
        this.o = o;
        this.dateFormat = o.getDatePattern() == null ? null
                : DateTimeFormatter.ofPattern(o.getDatePattern()).withZone(ZoneOffset.UTC);
    }

    String render(Object value) {
        return safe(text(value));
    }

    private String text(Object v) {
        if (v == null) return o.getSettings().getNullValue();
        if (v instanceof String s) return s;                          // "00123" stays "00123"
        if (v instanceof BigDecimal d) return d.toPlainString();      // never 1E+10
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
        if (v instanceof Collection<?> items) {
            return items.stream().map(this::text).collect(Collectors.joining(o.getArrayJoin()));
        }
        throw new CSVException(ErrorCode.UNSUPPORTED_VALUE, "Unsupported value type "
                + v.getClass().getName() + ". POJOs are not supported; convert to a Map first");
    }

    private String format(TemporalAccessor t) {
        if (dateFormat == null) {
            return t.toString();                                       // ISO-8601
        }
        try {
            return dateFormat.format(t);
        } catch (DateTimeException e) {
            throw new CSVException(ErrorCode.UNSUPPORTED_VALUE,
                    "datePattern '" + o.getDatePattern() + "' cannot format " + t, e);
        }
    }

    /** OWASP CSV injection guard. Real numbers such as -20 are left alone. */
    String safe(String s) {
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
""")

doc.filepath("ConversionResult.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.ErrorCode;

import java.nio.file.Path;
import java.util.List;

public record ConversionResult(int inputRecords, int writtenRows, List<String> columns,
                               List<RecordError> skipped, Path output) {

    /** True when every input record was written. */
    public boolean isComplete() {
        return skipped.isEmpty() && writtenRows == inputRecords;
    }

    public String summary() {
        return "input=" + inputRecords + ", written=" + writtenRows + ", skipped=" + skipped.size()
                + (output == null ? "" : ", file=" + output);
    }

    void verifyRowCount() {
        if (writtenRows + skipped.size() != inputRecords) {
            throw new CSVException(ErrorCode.ROW_COUNT_MISMATCH, "Row count mismatch: " + summary());
        }
    }

    ConversionResult withOutput(Path path) {
        return new ConversionResult(inputRecords, writtenRows, columns, skipped, path);
    }
}
""")

doc.filepath("CsvConverter.java")
doc.code(r"""
package com.smbc.raft.core.csv.convert;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CsvFormats;
import com.smbc.raft.core.csv.ErrorCode;
import com.smbc.raft.core.csv.SafeFileWriter;
import com.smbc.raft.core.csv.convert.ConvertOptions.MissingField;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.file.Path;
import java.util.*;

/** Entry point: Collections / JSON / XML -> CSV file, Writer or String. */
public final class CsvConverter {

    private final Map<CsvInput.Type, InputParser> parsers = new EnumMap<>(CsvInput.Type.class);
    private final RowBuilder rowBuilder = new RowBuilder();
    private final RowFlattener flattener = new RowFlattener();

    public CsvConverter() {
        InputParser json = new JsonInputParser();
        InputParser xml = new XmlInputParser();
        parsers.put(CsvInput.Type.JSON_FILE, json);
        parsers.put(CsvInput.Type.JSON_STRING, json);
        parsers.put(CsvInput.Type.XML_FILE, xml);
        parsers.put(CsvInput.Type.XML_STRING, xml);
    }

    /** Extension point: replace a parser without touching the pipeline. */
    public CsvConverter withParser(CsvInput.Type type, InputParser parser) {
        parsers.put(type, Objects.requireNonNull(parser, "parser must not be null"));
        return this;
    }

    public ConversionResult toFile(CsvInput input, Path target, ConvertOptions options) {
        ConversionResult result = SafeFileWriter.write(target, options.isOverwrite(),
                options.getSettings(), writer -> toWriter(input, writer, options));
        return result.withOutput(target.toAbsolutePath());
    }

    public String toCsvString(CsvInput input, ConvertOptions options) {
        StringWriter out = new StringWriter();
        toWriter(input, out, options);
        return out.toString();
    }

    /** Writes CSV to the given writer; the caller owns (and closes) the writer. */
    public ConversionResult toWriter(CsvInput input, Writer out, ConvertOptions options) {
        Objects.requireNonNull(input, "input must not be null");
        Objects.requireNonNull(options, "options must not be null");

        Object data = input.type() == CsvInput.Type.COLLECTION
                ? input.payload() : parserFor(input).parse(input, options);

        ErrorSink errors = new ErrorSink(options.getErrorMode());
        List<SourceRecord> records = rowBuilder.build(data, options, errors);
        int rejectedWhileBuilding = errors.count();
        List<SourceRecord> rows = records.stream()
                .map(r -> new SourceRecord(r.index(), flattener.flatten(r.values(), options)))
                .toList();
        List<String> columns = resolveColumns(rows, options);
        ValueRenderer renderer = new ValueRenderer(options);

        int written = 0;
        try {
            CSVPrinter printer = new CSVPrinter(out, CsvFormats.write(options.getSettings(), null));
            if (options.isWriteHeader() && !columns.isEmpty()) {
                List<String> header = new ArrayList<>();
                for (String column : columns) {
                    header.add(renderer.safe(options.getHeaders().getOrDefault(column, column)));
                }
                printer.printRecord(header);
            }
            for (SourceRecord row : rows) {
                List<String> cells;
                try {
                    cells = renderRow(row, columns, renderer, options);
                } catch (CSVException e) {
                    errors.reject(row.index(), e.getCode(), e.getMessage());
                    continue;
                }
                printer.printRecord(cells);
                written++;
            }
            printer.flush();
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write CSV output", e);
        }

        ConversionResult result = new ConversionResult(records.size() + rejectedWhileBuilding,
                written, columns, errors.errors(), null);
        if (options.isStrictRowCount()) {
            result.verifyRowCount();
        }
        return result;
    }

    private static List<String> renderRow(SourceRecord row, List<String> columns,
                                          ValueRenderer renderer, ConvertOptions o) {
        List<String> cells = new ArrayList<>(columns.size());
        for (String column : columns) {
            if (row.values().containsKey(column)) {
                cells.add(renderer.render(row.values().get(column)));
            } else if (o.getMissingField() == MissingField.FAIL) {
                throw new CSVException(ErrorCode.MISSING_FIELD, "missing field '" + column + "'");
            } else {
                cells.add("");
            }
        }
        return cells;
    }

    private static List<String> resolveColumns(List<SourceRecord> rows, ConvertOptions o) {
        if (!o.getColumns().isEmpty()) {
            return o.getColumns();
        }
        Set<String> seen = new LinkedHashSet<>();
        rows.forEach(r -> seen.addAll(r.values().keySet()));
        return List.copyOf(seen);
    }

    private InputParser parserFor(CsvInput input) {
        InputParser parser = parsers.get(input.type());
        if (parser == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "No parser for " + input.type());
        }
        return parser;
    }
}
""")
doc.note("In FAIL_FAST mode a failed conversion throws before " + c("SafeFileWriter") + " moves the temp "
         "file. The target file is never left half-written.")

# =====================================================================================
# 7. Usage
# =====================================================================================
doc.page_break()
doc.h1("7. Usage")
doc.h2("From Java")
doc.code(r"""
CsvConverter converter = new CsvConverter();

// List of Maps -> file, defaults
List<Map<String, Object>> trades = List.of(Map.of("id", "00123"), Map.of("id", "00456"));
converter.toFile(CsvInput.of(trades), Path.of("target/evidence/trades.csv"),
        ConvertOptions.defaults());

// Map of Lists -> String, pipe-delimited, LF
Map<String, List<String>> columnsMap = new LinkedHashMap<>();
columnsMap.put("id", List.of("00123", "00456"));
columnsMap.put("ccy", List.of("USD", "EUR"));
String csv = converter.toCsvString(CsvInput.of(columnsMap),
        ConvertOptions.builder()
                .settings(CsvSettings.builder().delimiter('|')
                        .lineEnding(CsvSettings.LineEnding.LF).build())
                .build());

// XML file -> file, using a stored profile, skip bad records and report them
ConversionResult result = converter.toFile(
        CsvInput.xmlFile(Path.of("src/test/resources/data/trades.xml")),
        Path.of("target/evidence/trades-from-xml.csv"),
        ConvertOptions.fromJson(Path.of("src/test/resources/csv-profiles/trades-xml.json")));
if (!result.isComplete()) {
    LOG.warn("CSV conversion skipped records: {} -> {}", result.summary(), result.skipped());
}
""")

doc.h2("From a Cucumber step")
doc.code(r"""
@When("I convert {string} to CSV {string} using profile {string}")
public void convertToCsv(String source, String target, String profile) {
    Path in = Path.of(source);
    CsvInput input = source.endsWith(".xml") ? CsvInput.xmlFile(in) : CsvInput.jsonFile(in);
    ConversionResult result = new CsvConverter().toFile(input, Path.of(target),
            ConvertOptions.fromJson(Path.of("src/test/resources/csv-profiles", profile + ".json")));
    Assert.assertTrue(result.isComplete(), result.summary() + " " + result.skipped());   // TestNG
}
""")

# =====================================================================================
# 8. Errors, extension, limits
# =====================================================================================
doc.h1("8. Error handling")
doc.table([
    ["Error code", "Raised when", "Fail-fast", "Skip mode"],
    ["INVALID_INPUT", "Null input, empty string, bad options file, header clash", "Throws", "Throws"],
    ["FILE_NOT_FOUND", "Input file missing", "Throws", "Throws"],
    ["PARSE_ERROR", "Malformed JSON or XML, with line and column", "Throws", "Throws"],
    ["RECORD_PATH_NOT_FOUND", "Record path segment missing", "Throws", "Throws"],
    ["UNSUPPORTED_SHAPE", "Input is not a supported shape, or one item has the wrong type",
     "Throws", "Whole input: throws. One item: skipped"],
    ["ROW_WIDTH_MISMATCH", "List of Lists row has a different length to the header", "Throws",
     "Skipped"],
    ["MISSING_FIELD", "Column missing and missingField = FAIL", "Throws", "Skipped"],
    ["UNSUPPORTED_VALUE", "POJO or other unknown type inside the data, bad datePattern", "Throws",
     "Skipped"],
    ["UNSAFE_VALUE", "Formula-like value and injectionMode = REJECT", "Throws", "Skipped"],
    ["ROW_COUNT_MISMATCH", "Input does not equal written plus skipped", "Throws", "Throws"],
    ["FILE_EXISTS / WRITE_ERROR", "Target exists with overwrite = false, or an I/O failure", "Throws",
     "Throws"],
], [115, 225, 55, 115])
doc.p("Problems with the whole input always throw, because nothing useful can be written. Problems "
      "with a single record follow " + c("errorMode") + ". Skipped records keep their input index, so "
      "testers can find them in the source file.")

doc.h1("9. Extending later")
doc.bullets([
    "<b>New input format, such as YAML or Excel.</b> Add an enum value to " + c("CsvInput.Type") +
    ", one factory method, and one " + c("InputParser") + " that returns Maps and Lists. Register it in the "
    "constructor or with " + c("withParser") + ". Nothing else changes.",
    "<b>New input shape.</b> Add an enum value to " + c("DataShape") + ", one detection rule and one "
    "method in " + c("RowBuilder") + ".",
    "<b>Row explosion, one row per array item.</b> Add " + c("EXPLODE") + " to " + c("ArrayMode") +
    " in " + c("RowFlattener") + ". The row-count check then needs the expanded count.",
    "<b>Very large files.</b> Replace the JSON and XML parsers with streaming versions that emit "
    "records at the record path. The rest of the pipeline already works row by row.",
])

doc.h1("10. Known limits")
doc.bullets([
    "Map keys that contain a dot cannot be addressed in " + c("recordPath") + ", and they collide with "
    "flattened names.",
    "XML namespaces are dropped, and only local names are used. Mixed content, meaning text between "
    "child elements, is joined into " + c("#text") + ".",
    "Arrays of objects always produce indexed columns. Records with different array lengths produce "
    "different column sets, and the union is written with empty cells.",
    "JSON input is parsed fully into memory. Jackson's default read limits apply, such as maximum "
    "nesting depth and string length.",
])

doc.h1("11. Relationship to existing designs")
doc.bullets([
    "<b>CSV PR review.</b> The converter depends on the shared classes proposed there. Merge that PR "
    "first.",
    "<b>Evidence Export design</b> (" + c("docs/RAFT-Core-Evidence-Export-Implementation.pdf") + "). "
    "It proposes separate " + c("JsonRecordReader") + ", " + c("XmlRecordReader") + " and " +
    c("CsvFileWriter") + " classes. This converter covers the same JSON and XML to CSV path. Build "
    "only one of them. The Field/Value vertical layout from that design can be added here as one more "
    + c("DataShape") + " if DiffCLI needs it.",
    "<b>data/CSVReader.</b> It is deprecated by the PR review and delegates to " + c("CSVManager") + ".",
])

doc.h1("12. Test checklist")
doc.table([
    ["Area", "Case"],
    ["Shapes", "Each of the six shapes. Empty List. Empty Map. Set with LinkedHashSet order."],
    ["Shapes", "List of Lists without a header and without columns gives INVALID_INPUT."],
    ["Shapes", "A POJO in a Map gives UNSUPPORTED_VALUE. A POJO list gives UNSUPPORTED_SHAPE."],
    ["Columns", "Explicit order, renamed headers, missing field EMPTY versus FAIL."],
    ["Nested", "Deep object, simple array JOIN and INDEX, array of objects, separator change."],
    ["JSON", "Record path hit and miss, duplicate key, malformed JSON with line number, BOM file."],
    ["XML", "Attributes, repeating tags, single tag with forceList, CDATA, XXE payload rejected."],
    ["Accuracy", "00123, 1500.50, 1E+10 BigDecimal, Double 0.1, LocalDate, Instant with datePattern."],
    ["Format", "Delimiter, quotes in values, embedded newline, CRLF and LF, nullValue, BOM on."],
    ["Safety", "=SUM(A1), +cmd, -20, @user with ESCAPE, REJECT and OFF. Header guarded."],
    ["Errors", "Skip mode result lists the index and code. Fail-fast leaves no output and no temp file."],
    ["Write", "overwrite=false on an existing file, missing parent folder, row count verified."],
], [70, 440])

doc.build()
