"""
Generates docs/RAFT-Core-Evidence-Export-Implementation.pdf
Run: python docs/generate_evidence_export_pdf.py
"""
from xml.sax.saxutils import escape
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.lib import colors
from reportlab.lib.enums import TA_LEFT
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle,
    Preformatted, PageBreak, HRFlowable, ListFlowable, ListItem
)

OUT = "docs/RAFT-Core-Evidence-Export-Implementation.pdf"

styles = getSampleStyleSheet()

title_style = ParagraphStyle("TitleCustom", parent=styles["Title"], fontSize=20, spaceAfter=4)
subtitle_style = ParagraphStyle("Subtitle", parent=styles["Normal"], fontSize=10, textColor=colors.grey, spaceAfter=18)
h1 = ParagraphStyle("H1", parent=styles["Heading1"], fontSize=15, spaceBefore=18, spaceAfter=8, textColor=colors.HexColor("#1F3864"))
h2 = ParagraphStyle("H2", parent=styles["Heading2"], fontSize=12.5, spaceBefore=12, spaceAfter=6, textColor=colors.HexColor("#2E5395"))
body = ParagraphStyle("BodyCustom", parent=styles["BodyText"], fontSize=9.7, leading=14, spaceAfter=8, alignment=TA_LEFT)
note = ParagraphStyle("Note", parent=body, textColor=colors.HexColor("#555555"), leftIndent=10, fontSize=9.2)
filepath_style = ParagraphStyle("FilePath", parent=body, fontName="Courier-Bold", fontSize=9.3,
                                 textColor=colors.HexColor("#1F3864"), spaceBefore=4, spaceAfter=4)
code_style = ParagraphStyle("Code", fontName="Courier", fontSize=7.6, leading=9.6,
                             backColor=colors.HexColor("#F4F4F4"), borderPadding=6,
                             borderColor=colors.HexColor("#DDDDDD"), borderWidth=0.5,
                             spaceBefore=4, spaceAfter=10)

elements = []


def h1_(text):
    elements.append(Paragraph(text, h1))


def h2_(text):
    elements.append(Paragraph(text, h2))


def p(text):
    elements.append(Paragraph(text, body))


def n(text):
    elements.append(Paragraph(text, note))


def fp(text):
    elements.append(Paragraph(escape(text), filepath_style))


def code(text):
    elements.append(Preformatted(text, code_style))


def rule():
    elements.append(HRFlowable(width="100%", thickness=0.6, color=colors.HexColor("#CCCCCC"), spaceBefore=6, spaceAfter=10))


def bullets(items):
    elements.append(ListFlowable(
        [ListItem(Paragraph(i, body), leftIndent=6) for i in items],
        bulletType="bullet", start="circle", leftIndent=14
    ))


def styled_table(data, col_widths, align_top=False):
    t = Table(data, colWidths=col_widths)
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#1F3864")),
        ("TEXTCOLOR", (0, 0), (-1, 0), colors.white),
        ("FONTNAME", (0, 0), (-1, 0), "Helvetica-Bold"),
        ("FONTSIZE", (0, 0), (-1, -1), 8.6),
        ("GRID", (0, 0), (-1, -1), 0.5, colors.HexColor("#CCCCCC")),
        ("VALIGN", (0, 0), (-1, -1), "TOP" if align_top else "MIDDLE"),
        ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#F7F9FC")]),
        ("LEFTPADDING", (0, 0), (-1, -1), 6),
        ("TOPPADDING", (0, 0), (-1, -1), 5),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
    ]))
    elements.append(t)
    elements.append(Spacer(1, 10))


# ---------------------------------------------------------------- Title
elements.append(Paragraph("RAFT Core — Evidence Export Utility", title_style))
elements.append(Paragraph(
    "JSON / XML / SQL &#8594; neutral record model &#8594; CSV &nbsp;|&nbsp; "
    "Implementation reference (with error handling) &nbsp;|&nbsp; 29 Oct 2026", subtitle_style))
rule()

# ---------------------------------------------------------------- 1. Objective
h1_("1. Objective")
p("RAFT Core needs to provide DiffCLI with file-based (CSV) evidence for COR reconciliation, regardless of "
  "which format that evidence originates in. COR evidence today comes from three different sources: a JSON "
  "validation-summary file, an XML (Surefire-style) test-execution report, and a SQL query executed against "
  "a database. DiffCLI itself only consumes file-based actual/expected CSV datasets — it does not read JSON, "
  "XML, or a database directly, and it is not RAFT Core's job to match/compare/classify mismatches; that stays "
  "inside DiffCLI.")
p("<b>RAFT Core's responsibility:</b> read each source format, normalise it into one common in-memory shape "
  "(<font face='Courier'>List&lt;Map&lt;String,String&gt;&gt;</font>), and write that out as CSV. "
  "<b>DiffCLI's responsibility:</b> everything after that — matching, comparison, mismatch classification, "
  "reconciliation reporting.")

# ---------------------------------------------------------------- 2. Architecture
h1_("2. Architecture Overview")
code(
"""JSON file  ----\\
                   +--> [Reader / auto-detect]  --> List<Map<String,String>>  --+
XML file   ----/                                                               |
                                                                                v
SQL file + DB  -----------> DataBaseManager.runQuery() -----------------> CsvFileWriter.write()
                             (already returns the neutral shape -                 |
                              no new reader needed)                               v
                                                                           actual-result.csv
                                                                           test-execution-result.csv
                                                                           ma-query-result.csv  ...
""")
p("Four new classes implement this, all under a new package <font face='Courier'>com.smbc.raft.core.io</font>. "
  "Nothing existing is modified.")

styled_table(
    [["File", "Responsibility", "New?"],
     ["EvidenceExportException.java", "Single unchecked exception type for all evidence read/write failures", "New"],
     ["CsvFileWriter.java", "Single sink — writes any List<Map<String,String>> to a CSV file", "New"],
     ["JsonRecordReader.java", "Reads a JSON file, auto-detects tabular-array vs nested-object shape", "New"],
     ["XmlRecordReader.java", "Reads an XML file in one of two explicit modes (tabular or flattened)", "New"],
     [".sql handling", "Read raw file text, execute via existing DataBaseManager.runQuery()", "No new file"]],
    col_widths=[130, 290, 65])

# ---------------------------------------------------------------- 3. Verified source files
h1_("3. Source Files Verified Against")
bullets([
    "<b>cor2-actual-result.json</b> &mdash; a single deeply-nested JSON object "
    "(<font face='Courier'>COR.DTCC.*</font>, <font face='Courier'>COR.MA.*</font>, "
    "<font face='Courier'>COR.Source.*</font>, <font face='Courier'>COR.Result.*</font>) &mdash; "
    "<i>not</i> a flat array of records.",
    "<b>cor2-test-execution-result.xml</b> &mdash; a Maven Surefire test-execution report "
    "(<font face='Courier'>&lt;testsuite tests=&quot;1&quot; errors=&quot;0&quot;...&gt;</font>, "
    "<font face='Courier'>&lt;property name=&quot;..&quot; value=&quot;..&quot;/&gt;</font>) &mdash; "
    "metadata/attributes, not repeating business records.",
    "<b>trade_event_data.sql</b> &mdash; a plain, ready-to-run <font face='Courier'>SELECT</font> query "
    "joining multiple tables, no <font face='Courier'>{param}</font> tokens or "
    "<font face='Courier'>--FILTER_CRITERIA</font> markers &mdash; genuinely tabular business data "
    "(UTI, Reporting Counterparty LEI, Action Type, Submission Status, ...).",
])
n("Because the JSON and XML files turned out to be nested/metadata shapes rather than flat tabular records, "
  "the readers below were designed to handle <i>both</i> the shape seen today and a flat-array shape that "
  "may appear in future, without requiring a code change later.")

elements.append(PageBreak())

# ---------------------------------------------------------------- 4. EvidenceExportException
h1_("4. EvidenceExportException.java")
fp("src/main/java/com/smbc/raft/core/io/EvidenceExportException.java")
p("A single unchecked exception type for every evidence-export failure (file not found, malformed JSON/XML, "
  "invalid XPath, I/O failure). Callers catch one type instead of a mix of raw "
  "<font face='Courier'>RuntimeException</font>, <font face='Courier'>JSONException</font>, "
  "<font face='Courier'>SAXException</font>, etc. leaking through from library internals.")
code(
"""package com.smbc.raft.core.io;

/** Unchecked exception for failures reading or writing COR evidence files (JSON/XML/CSV). */
public class EvidenceExportException extends RuntimeException {
    public EvidenceExportException(String message) {
        super(message);
    }

    public EvidenceExportException(String message, Throwable cause) {
        super(message, cause);
    }
}
""")

# ---------------------------------------------------------------- 5. CsvFileWriter
h1_("5. CsvFileWriter.java")
fp("src/main/java/com/smbc/raft/core/io/CsvFileWriter.java")
p("Pure Java, no Cucumber/TestDataManager/domain coupling. Writes UTF-8 CSV, escapes commas/quotes/line-breaks "
  "per RFC 4180, creates parent directories, preserves the given column order, and supports header-only "
  "(empty record list) output.")
p("<b>Error handling:</b> fail-fast null checks on all three parameters (a null argument is a caller bug, "
  "reported immediately instead of surfacing as an NPE deep inside stream processing); rejects an empty "
  "<font face='Courier'>columns</font> list explicitly (a CSV needs at least a header row); wraps any I/O "
  "failure in <font face='Courier'>EvidenceExportException</font> with the output path included.")
code(
"""package com.smbc.raft.core.io;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public final class CsvFileWriter {

    private CsvFileWriter() { }

    public static void write(Path outputFile, List<String> columns, List<Map<String, String>> records) {
        Objects.requireNonNull(outputFile, "outputFile must not be null");
        Objects.requireNonNull(columns, "columns must not be null");
        Objects.requireNonNull(records, "records must not be null");
        if (columns.isEmpty()) {
            throw new IllegalArgumentException("columns must not be empty - a CSV needs at least a header row");
        }

        try {
            if (outputFile.getParent() != null) {
                Files.createDirectories(outputFile.getParent());
            }
            try (BufferedWriter writer = Files.newBufferedWriter(outputFile, StandardCharsets.UTF_8)) {
                writer.write(toCsvLine(columns));
                writer.newLine();
                for (Map<String, String> record : records) {
                    List<String> row = columns.stream().map(record::get).collect(Collectors.toList());
                    writer.write(toCsvLine(row));
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            throw new EvidenceExportException("Unable to write CSV file: " + outputFile, e);
        }
    }

    private static String toCsvLine(List<String> values) {
        return values.stream().map(CsvFileWriter::escape).collect(Collectors.joining(","));
    }

    private static String escape(String value) {
        if (value == null) return "";
        boolean needsQuoting = value.contains(",") || value.contains("\\"") || value.contains("\\n") || value.contains("\\r");
        String escaped = value.replace("\\"", "\\"\\"");
        return needsQuoting ? "\\"" + escaped + "\\"" : escaped;
    }
}
""")

elements.append(PageBreak())

# ---------------------------------------------------------------- 6. JsonRecordReader
h1_("6. JsonRecordReader.java")
fp("src/main/java/com/smbc/raft/core/io/JsonRecordReader.java")
p("Single entry point: <font face='Courier'>read(path)</font>. Auto-detects shape so the caller never needs "
  "to know or branch on it:")
bullets([
    "Root is a <font face='Courier'>JSONArray</font> and every element is a flat "
    "<font face='Courier'>JSONObject</font> (no nested object/array values) &rarr; treated as "
    "<b>tabular</b>: one row per element, original keys become columns.",
    "Anything else (a nested object, e.g. <font face='Courier'>cor2-actual-result.json</font>, or an array "
    "containing nested values) &rarr; <b>flattened</b> into <font face='Courier'>Field</font> / "
    "<font face='Courier'>Value</font> rows using dot/bracket paths "
    "(e.g. <font face='Courier'>COR.MA.RawRecordCount</font>).",
])
p("<b>Error handling:</b> file existence is checked up front with a clear "
  "<font face='Courier'>EvidenceExportException</font> message (rather than a generic I/O stack trace); "
  "an empty file is rejected explicitly; malformed JSON (<font face='Courier'>JSONException</font>, "
  "previously uncaught and left to propagate raw) is now caught and wrapped with the file path included.")
code(
"""package com.smbc.raft.core.io;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reads a JSON evidence file, auto-detecting shape:
 *  - flat array of flat objects          -> tabular rows   (keys = columns)
 *  - anything else (nested object/array) -> flattened Field/Value rows
 * Callers don't need to know or care which shape the source file uses today or in future.
 */
public final class JsonRecordReader {

    private JsonRecordReader() { }

    public static List<Map<String, String>> read(Path jsonFile) {
        Objects.requireNonNull(jsonFile, "jsonFile must not be null");
        if (!Files.exists(jsonFile)) {
            throw new EvidenceExportException("JSON evidence file not found: " + jsonFile);
        }

        Object root = parse(jsonFile);
        if (isFlatRecordArray(root)) {
            return readTabular((JSONArray) root);
        }
        List<Map<String, String>> rows = new ArrayList<>();
        walk("", root, rows);
        return rows;
    }

    private static Object parse(Path jsonFile) {
        String content;
        try {
            content = Files.readString(jsonFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new EvidenceExportException("Unable to read JSON file: " + jsonFile, e);
        }
        if (content.isBlank()) {
            throw new EvidenceExportException("JSON file is empty: " + jsonFile);
        }
        try {
            return new JSONTokener(content).nextValue();
        } catch (JSONException e) {
            throw new EvidenceExportException("Malformed JSON in file: " + jsonFile, e);
        }
    }

    private static boolean isFlatRecordArray(Object root) {
        if (!(root instanceof JSONArray array) || array.isEmpty()) {
            return false;
        }
        for (int i = 0; i < array.length(); i++) {
            if (!(array.get(i) instanceof JSONObject obj)) {
                return false;
            }
            for (String key : obj.keySet()) {
                Object value = obj.get(key);
                if (value instanceof JSONObject || value instanceof JSONArray) {
                    return false; // nested value inside an element -> not simple tabular
                }
            }
        }
        return true;
    }

    private static List<Map<String, String>> readTabular(JSONArray array) {
        List<Map<String, String>> records = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.getJSONObject(i);
            Map<String, String> record = new LinkedHashMap<>();
            for (String key : obj.keySet()) {
                record.put(key, obj.isNull(key) ? "" : obj.get(key).toString());
            }
            records.add(record);
        }
        return records;
    }

    private static void walk(String path, Object node, List<Map<String, String>> rows) {
        if (node instanceof JSONObject obj) {
            for (String key : obj.keySet()) {
                walk(path.isEmpty() ? key : path + "." + key, obj.get(key), rows);
            }
        } else if (node instanceof JSONArray array) {
            for (int i = 0; i < array.length(); i++) {
                walk(path + "[" + i + "]", array.get(i), rows);
            }
        } else {
            Map<String, String> row = new LinkedHashMap<>();
            row.put("Field", path);
            row.put("Value", (node == null || node == JSONObject.NULL) ? "" : node.toString());
            rows.add(row);
        }
    }
}
""")

elements.append(PageBreak())

# ---------------------------------------------------------------- 7. XmlRecordReader
h1_("7. XmlRecordReader.java")
fp("src/main/java/com/smbc/raft/core/io/XmlRecordReader.java")
p("Unlike JSON, XML has no structural signal (like an explicit Array type) that reliably distinguishes "
  "“repeating business records” from “nested summary/metadata” &mdash; both look like "
  "ordinary nested elements. Auto-detection would be unreliable, so two explicit entry points are provided "
  "and the caller picks based on what it knows about the source:")
bullets([
    "<font face='Courier'>readTabular(file, recordXPath)</font> &mdash; use when the XML <i>is</i> a list of "
    "records (e.g. <font face='Courier'>/Trades/Trade</font>). One row per matched element, child element "
    "names become columns.",
    "<font face='Courier'>readFlattened(file)</font> &mdash; use for reports, nested summaries, or config-style "
    "XML (e.g. the Surefire <font face='Courier'>cor2-test-execution-result.xml</font>). Always works "
    "regardless of shape: one row per attribute, one row per leaf element's text content, using path-based "
    "Field names.",
])
p("<b>Error handling:</b> file existence checked up front; the broad "
  "<font face='Courier'>catch (Exception e)</font> from the first draft (which silently swallowed unrelated "
  "bugs alongside real parse failures) is replaced with specific catches — malformed XML "
  "(<font face='Courier'>SAXException</font> / <font face='Courier'>ParserConfigurationException</font>), "
  "I/O failure, and invalid XPath syntax (<font face='Courier'>XPathExpressionException</font>) each get "
  "their own clear message. A blank <font face='Courier'>recordXPath</font> is rejected immediately. "
  "Includes an explicit XXE-injection guard (<font face='Courier'>disallow-doctype-decl</font>) since this "
  "parses external XML files.")
code(
"""package com.smbc.raft.core.io;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public final class XmlRecordReader {

    private XmlRecordReader() { }

    public static List<Map<String, String>> readTabular(Path xmlFile, String recordXPath) {
        Objects.requireNonNull(xmlFile, "xmlFile must not be null");
        if (recordXPath == null || recordXPath.isBlank()) {
            throw new IllegalArgumentException("recordXPath must not be null/blank");
        }

        Document document = parse(xmlFile);
        NodeList recordNodes;
        try {
            XPath xpath = XPathFactory.newInstance().newXPath();
            recordNodes = (NodeList) xpath.evaluate(recordXPath, document, XPathConstants.NODESET);
        } catch (XPathExpressionException e) {
            throw new EvidenceExportException("Invalid XPath '" + recordXPath + "' for file: " + xmlFile, e);
        }

        List<Map<String, String>> records = new ArrayList<>();
        for (int i = 0; i < recordNodes.getLength(); i++) {
            records.add(toRecord((Element) recordNodes.item(i)));
        }
        return records;
    }

    public static List<Map<String, String>> readFlattened(Path xmlFile) {
        Objects.requireNonNull(xmlFile, "xmlFile must not be null");
        Document document = parse(xmlFile);
        List<Map<String, String>> rows = new ArrayList<>();
        Element root = document.getDocumentElement();
        walk(root, root.getNodeName(), rows);
        return rows;
    }

    private static Document parse(Path xmlFile) {
        if (!Files.exists(xmlFile)) {
            throw new EvidenceExportException("XML evidence file not found: " + xmlFile);
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); // blocks XXE
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(xmlFile.toFile());
        } catch (ParserConfigurationException | SAXException e) {
            throw new EvidenceExportException("Malformed XML in file: " + xmlFile, e);
        } catch (IOException e) {
            throw new EvidenceExportException("Unable to read XML file: " + xmlFile, e);
        }
    }

    private static Map<String, String> toRecord(Element recordElement) {
        Map<String, String> record = new LinkedHashMap<>();
        NodeList children = recordElement.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                record.put(child.getNodeName(), child.getTextContent());
            }
        }
        return record;
    }

    private static void walk(Element element, String path, List<Map<String, String>> rows) {
        var attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attr = attributes.item(i);
            addRow(rows, path + "@" + attr.getNodeName(), attr.getNodeValue());
        }

        List<Element> childElements = new ArrayList<>();
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i).getNodeType() == Node.ELEMENT_NODE) {
                childElements.add((Element) children.item(i));
            }
        }

        Map<String, Long> tagCounts = childElements.stream()
                .collect(Collectors.groupingBy(Element::getNodeName, Collectors.counting()));
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (Element child : childElements) {
            String tag = child.getNodeName();
            int index = seen.merge(tag, 1, Integer::sum) - 1;
            String childPath = path + "/" + tag + (tagCounts.get(tag) > 1 ? "[" + index + "]" : "");
            walk(child, childPath, rows);
        }

        if (childElements.isEmpty()) {
            String text = element.getTextContent();
            if (text != null && !text.isBlank()) {
                addRow(rows, path, text.trim());
            }
        }
    }

    private static void addRow(List<Map<String, String>> rows, String field, String value) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("Field", field);
        row.put("Value", value);
        rows.add(row);
    }
}
""")

elements.append(PageBreak())

# ---------------------------------------------------------------- 8. SQL
h1_("8. SQL / Database Source — No New Class")
p("<font face='Courier'>trade_event_data.sql</font> is a plain, directly-executable query with no RAFT "
  "template tokens, and <font face='Courier'>DataBaseManager.runQuery(String)</font> "
  "(<font face='Courier'>DataBaseManager.java:60</font>) already returns "
  "<font face='Courier'>List&lt;Map&lt;String,String&gt;&gt;</font> &mdash; the exact neutral shape "
  "<font face='Courier'>CsvFileWriter</font> needs. No new reader class required for this source. Errors "
  "from this path (connection failure, bad SQL) come from the existing "
  "<font face='Courier'>DataBaseManager</font>/<font face='Courier'>RuntimeException</font> — they are "
  "<i>not</i> <font face='Courier'>EvidenceExportException</font>, so handle them separately (see Section 10).")
code(
"""String query = Files.readString(Path.of("trade_event_data.sql"));
List<Map<String, String>> maRecords = DataBaseManager.connect("SFTR").runQuery(query);"""
)
n("If a future .sql file uses RAFT-style <font face='Courier'>{param}</font> tokens or "
  "<font face='Courier'>--FILTER_CRITERIA</font> markers, resolve those first via "
  "<font face='Courier'>SQLManager.applyFilter(...)</font> before calling "
  "<font face='Courier'>getSQLQuery()</font> / <font face='Courier'>runQuery(...)</font>.")

# ---------------------------------------------------------------- 9. Error reference
h1_("9. Error Handling Reference")
p("What each exception means and where it comes from:")
styled_table(
    [["Exception", "Meaning"],
     ["IllegalArgumentException /\nNullPointerException", "A caller bug - null/empty/blank argument passed "
      "(programmer error, not a data problem)."],
     ["EvidenceExportException\n(\"... not found\")", "The given file path does not exist."],
     ["EvidenceExportException\n(\"Malformed JSON...\")", "The JSON file is corrupt or not valid JSON."],
     ["EvidenceExportException\n(\"Malformed XML...\")", "The XML file is corrupt or not valid XML."],
     ["EvidenceExportException\n(\"Invalid XPath...\")", "The recordXPath passed to readTabular() has bad syntax."],
     ["EvidenceExportException\n(\"Unable to write CSV...\")", "Output path is not writable (permissions, disk full, etc.)."],
     ["Any other RuntimeException\n(from DataBaseManager)", "Database connection/query failure - unrelated to "
      "evidence-file parsing, comes from the existing SQL execution path."]],
    col_widths=[160, 325], align_top=True)

elements.append(PageBreak())

# ---------------------------------------------------------------- 10. Usage
h1_("10. Complete Usage — Steps")
p("<b>Step 1 — add the four files</b> to the project at:")
code(
"""src/main/java/com/smbc/raft/core/io/EvidenceExportException.java
src/main/java/com/smbc/raft/core/io/CsvFileWriter.java
src/main/java/com/smbc/raft/core/io/JsonRecordReader.java
src/main/java/com/smbc/raft/core/io/XmlRecordReader.java""")

p("<b>Step 2 — decide the output directory</b> (actual vs. expected evidence):")
code("""Path actualDir = Path.of("evidence", "actual", "COR-2");""")

p("<b>Step 3 — wrap each source in its own try/catch</b>, so one source failing doesn't silently corrupt or "
  "skip the others, and the failure is clearly attributed to the right source:")
code(
"""try {
    List<Map<String, String>> xmlRows = XmlRecordReader.readFlattened(Path.of("cor2-test-execution-result.xml"));
    CsvFileWriter.write(actualDir.resolve("test-execution-result.csv"), List.of("Field", "Value"), xmlRows);
} catch (EvidenceExportException e) {
    Hooks.getScenario().log("XML evidence export failed: " + e.getMessage());
    throw e;   // or: log and continue, if partial evidence is acceptable
}

try {
    List<Map<String, String>> jsonRecords = JsonRecordReader.read(Path.of("cor2-actual-result.json"));
    List<String> jsonColumns = jsonRecords.isEmpty() ? List.of() : List.copyOf(jsonRecords.get(0).keySet());
    CsvFileWriter.write(actualDir.resolve("actual-result.csv"), jsonColumns, jsonRecords);
} catch (EvidenceExportException e) {
    Hooks.getScenario().log("JSON evidence export failed: " + e.getMessage());
    throw e;
}

try {
    String query = Files.readString(Path.of("trade_event_data.sql"));
    List<Map<String, String>> maRecords = DataBaseManager.connect("SFTR").runQuery(query);
    List<String> maColumns = maRecords.isEmpty() ? List.of() : List.copyOf(maRecords.get(0).keySet());
    CsvFileWriter.write(actualDir.resolve("ma-query-result.csv"), maColumns, maRecords);
} catch (EvidenceExportException e) {
    Hooks.getScenario().log("SQL evidence export failed: " + e.getMessage());
    throw e;
} catch (RuntimeException e) {
    // Database connection/query errors are NOT EvidenceExportException
    Hooks.getScenario().log("Database query failed: " + e.getMessage());
    throw e;
}""")

p("<b>Step 4</b> — consult Section 9 to interpret whichever exception is thrown.")
p("<b>Step 5 — run.</b> Three CSV files land in "
  "<font face='Courier'>evidence/actual/COR-2/</font>: <font face='Courier'>test-execution-result.csv</font>, "
  "<font face='Courier'>actual-result.csv</font> (both narrow Field/Value form), and "
  "<font face='Courier'>ma-query-result.csv</font> (wide business-record form, one row per trade). The "
  "differing shapes are intentional — they reflect the differing nature of the underlying data.")

elements.append(PageBreak())

# ---------------------------------------------------------------- 11. Scope
h1_("11. Scope &amp; Limitations")
styled_table(
    [["Source", "Coverage"],
     ["JSON", "Fully automatic — flat array or deeply nested object, both shapes self-detected."],
     ["XML", "Two explicit modes; caller must know which shape the source XML has "
              "(no reliable auto-detection, unlike JSON)."],
     ["SQL / DB", "Plain queries only. RAFT-style {param}/--FILTER_CRITERIA templates need "
                   "SQLManager.applyFilter() first."]],
    col_widths=[80, 405], align_top=True)

p("<b>Not covered</b> &mdash; explicitly out of scope for this implementation:")
bullets([
    "Other file formats (Excel/.xlsx, fixed-width text, YAML, Avro/Parquet, custom delimited) — would "
    "need a new reader class following the same pattern (parse &rarr; List&lt;Map&lt;String,String&gt;&gt; "
    "&rarr; CsvFileWriter).",
    "Automatic XML shape detection — remains a manual choice between readTabular/readFlattened.",
    "Mixed-shape JSON arrays (some elements flat, some nested) — the whole array falls back to "
    "flattened mode rather than a hybrid output.",
    "Non-UTF-8 source encodings.",
    "Very large files — the whole file is loaded into memory; no streaming parser.",
])

# ---------------------------------------------------------------- 12. Impact
h1_("12. Impact")
bullets([
    "Fully additive — 4 new files in a new package (<font face='Courier'>com.smbc.raft.core.io</font>), "
    "zero existing files modified.",
    "No new Maven dependency — <font face='Courier'>org.json</font> and <font face='Courier'>javax.xml</font> "
    "are already available in the project.",
    "Each reader is independently unit-testable — feed it a sample file, assert on the resulting "
    "<font face='Courier'>List&lt;Map&lt;String,String&gt;&gt;</font>, including negative tests for missing/"
    "malformed files now that error paths are explicit.",
])

doc = SimpleDocTemplate(
    OUT, pagesize=A4,
    topMargin=18 * mm, bottomMargin=16 * mm, leftMargin=16 * mm, rightMargin=16 * mm,
    title="RAFT Core - Evidence Export Utility", author="RAFT Core"
)
doc.build(elements)
print("Wrote", OUT)
