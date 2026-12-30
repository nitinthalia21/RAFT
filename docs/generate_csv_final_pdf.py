"""
Generates docs/RAFT-Core-CSV-Final-Design-and-Review.pdf
Run from repo root: python docs/generate_csv_final_pdf.py

The Java shown in the PDF is read from docs/csv-reference/src, the same files that were
compiled and tested (64 JUnit tests), so the document and the code cannot drift apart.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from _raft_pdf_kit import (PdfDoc, c, Paragraph, BODY, H2, CELL, CELL_HEAD, Table, TableStyle,  # noqa: E402
                           colors, SEVERITY_COLOURS, Preformatted, CODE, NAVY)

OUT = os.path.join(HERE, "RAFT-Core-CSV-Final-Design-and-Review.pdf")
SRC = os.path.join(HERE, "csv-reference", "src", "main", "java", "com", "smbc", "raft", "core", "csv")


def java(*parts):
    with open(os.path.join(SRC, *parts), encoding="utf-8") as f:
        return f.read()


doc = PdfDoc(
    OUT,
    "RAFT Core - CSV Utility: PR Review, Improvements and CSV Export",
    "Branch feature/csv-handling-utility &nbsp;|&nbsp; package com.smbc.raft.core.csv &nbsp;|&nbsp; "
    "Input: List, Set, Map, 2D array, .json, .xml, .xlsx, .xls &nbsp;|&nbsp; Output: .csv &nbsp;|&nbsp; "
    "03 Nov 2026",
    "RAFT Core - CSV Utility: final design and review",
)

# =====================================================================================
# 1. Summary
# =====================================================================================
doc.h1("1. Summary")
doc.p("This document replaces the two earlier PDFs. It has three parts. Part A is the review of the CSV "
      "utility PR, with line, issue, reason and code change. Part B is the improved version of the four "
      "existing classes. Every original method signature still works, and new methods make them more "
      "flexible. Part C is the CSV export feature, which turns collections, JSON, XML and Excel into a "
      "CSV file.")
doc.p("All Java in this document was compiled with Java 17 and tested. The same files are in "
      + c("docs/csv-reference/src") + ", laid out like the Maven project, so they can be copied straight "
      "into " + c("src/main/java") + " and " + c("src/test/java") + ".")

doc.h2("Verification")
doc.table([
    ["Check", "Result"],
    ["CSVManagerTest (JUnit 4)", "30 tests pass: original behaviour, PR fixes, settings, new methods, "
     "backward compatibility, parallel writes"],
    ["CsvExporterTest (JUnit 4)", "34 tests pass: all eight input shapes, edge cases, JSON, XML, .xlsx, "
     ".xls, error modes, safe write"],
    ["Large Excel file", "500,000 rows x 10 columns (20 MB .xlsx) exported to CSV in about 14 seconds "
     "with the Java heap capped at 64 MB. All 500,000 rows read back."],
    ["Same file, normal POI reader", "OutOfMemoryError at 64 MB, which is why .xlsx is streamed"],
    ["Libraries used", "commons-csv 1.14.1, commons-io 2.20.0, POI 5.4.1, Jackson 2.21.6, Lombok, JUnit 4.13.2"],
], [140, 370])

doc.h2("Confidence")
doc.table([
    ["Area", "Score", "Reason"],
    ["Overall design", "90", "Built and tested end to end. No test forced a design change."],
    ["Data shapes", "95", "All eight shapes and the edge cases pass with exact CSV output checked."],
    ["Data accuracy", "90", "Leading zeros, decimals, big numbers, dates, Excel formats and row counts tested."],
    ["Excel input", "85", "Streaming, .xls, number formats, time cells, error cells and wide rows tested."],
    ["Ready to merge", "85", "Needs the full RAFT regression run after the commons-io upgrade, and a "
     "trial on real SMBC files."],
], [110, 45, 355])

doc.h2("Decisions taken as defaults")
doc.p("Each of these was an open question. A default was needed to build the code. Every one is an option "
      "and can be changed without code changes.")
doc.table([
    ["Question", "Default", "Option"],
    ["Excel currency, thousands and percent cells", "Plain number: $1,500.50 becomes 1500.50, 12.5% "
     "becomes 0.125", c("excelNumbers = DISPLAYED") + " keeps the shown text"],
    ["Excel error cells such as #N/A", "The record is rejected with UNSUPPORTED_VALUE", c("errorMode")],
    ["Excel row with data beyond the header", "The record is rejected with ROW_WIDTH_MISMATCH",
     c("errorMode")],
    ["Largest .json or .xml file", "100 MB, then a clear error", c("maxInputMegabytes")],
    ["XML nesting depth", "100 levels", c("maxXmlDepth")],
    ["Most columns in one CSV", "1,000", c("maxColumns")],
    ["writeCsv on an existing file", "Still overwrites, as today, but safely", "New overload with "
     + c("overwrite=false")],
], [150, 210, 150])

# =====================================================================================
# Part A - PR review comments
# =====================================================================================
COMMENTS = [
    dict(
        id="CSV-01", sev="Blocker", file="CSVManager.java", lines="191-197", method="updateCell",
        title="Unknown column is silently ignored",
        issue="If " + c("columnName") + " is not a header, no cell matches. The file is rewritten unchanged "
              "and the method returns normally.",
        why="A step that updates a misspelt column reports success while nothing changed, which is a false "
            "pass in test evidence. " + c("readCell") + " already rejects unknown columns.",
        current=r"""
for (String header : parser.getHeaderNames()) {
    if (i == rowNumber && header.equals(columnName)) {
        row.add(newValue);
    } else {
        row.add(record.get(header));
    }
}""",
        fix=r"""
int column = CSVUtils.requireColumn(parser, columnName, file);   // once, before the loop
for (CSVRecord record : parser) {
    List<String> row = new ArrayList<>(record.toList());
    if (where.test(record.toMap())) {
        row.set(column, newValue);
    }
    printer.printRecord(row);
}
// Full code: CSVManager.updateWhere(...) in Part B""",
    ),
    dict(
        id="CSV-02", sev="Blocker", file="CSVManager.java", lines="161, 217", method="updateCell, deleteRow",
        title="Fixed temp file name collides in parallel runs",
        issue="The temp file is always " + c("filePath + \".tmp\"") + ".",
        why="Two scenarios writing the same file in parallel share one temp file and corrupt each other. A "
            "leftover " + c(".tmp") + " from a killed run is reused.",
        current=r"""
Path tempFile = Paths.get(filePath + ".tmp");""",
        fix=r"""
// CSVUtils.writeSafely(...) - unique temp file in the same folder, then atomic move
temp = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
...
replaceOriginalFile(temp, file);""",
    ),
    dict(
        id="CSV-03", sev="Major", file="CSVManager.java", lines="27, 51, 69, 90",
        method="readCell, readRow, readCsv, findRows",
        title="Whole file loaded into memory for every read",
        issue=c("parser.getRecords()") + " loads every record even when one cell is needed.",
        why="Reading row 2 of a 500,000-row feed loads all 500,000 rows. Streaming stops early and keeps "
            "memory flat.",
        current=r"""
List<CSVRecord> records = parser.getRecords();
CSVRecord record = records.get(rowNumber);""",
        fix=r"""
private static CSVRecord findRecord(CSVParser parser, int rowNumber, Path file) {
    int count = 0;
    for (CSVRecord record : parser) {          // streamed, stops at the row
        if (count == rowNumber) {
            return record;
        }
        count++;
    }
    throw outOfBounds(rowNumber, count, file);
}""",
    ),
    dict(
        id="CSV-04", sev="Major", file="CSVManager.java", lines="92-95", method="findRowsByColumnValue",
        title="Column check runs inside the loop",
        issue="For a header-only file the loop never runs, so an unknown column returns an empty list "
              "instead of an error.",
        why="An empty result for a wrong column looks like 'no matching rows', so the test passes for the "
            "wrong reason.",
        current=r"""
for (CSVRecord record : parser.getRecords()) {
    if (!record.isMapped(columnName)) {
        throw new CSVException("Column not found : " + columnName);
    }""",
        fix=r"""
CSVUtils.requireColumn(parser, columnName, file);     // once, from the header
for (CSVRecord record : parser) { ... }""",
    ),
    dict(
        id="CSV-05", sev="Major", file="CSVManager.java", lines="97", method="findRowsByColumnValue",
        title="NullPointerException when value is null",
        issue=c("value.equals(...)") + " throws when the caller passes null.",
        why="Cucumber data tables can pass null for an empty cell, and the caller gets a bare NPE.",
        current=r"""if (value.equals(record.get(columnName))) {""",
        fix=r"""if (Objects.equals(value, actual)) {""",
    ),
    dict(
        id="CSV-06", sev="Major", file="CSVManager.java", lines="115-122", method="writeCsv",
        title="Write is not safe: no folders, half-written file on failure",
        issue=c("Files.newBufferedWriter(path)") + " fails when the folder is missing and leaves a "
              "half-written file if a row fails. There is no way to refuse an overwrite.",
        why="A failed write leaves a corrupt file that the next step reads as valid. Expected-result files "
            "can be replaced by mistake.",
        current=r"""
try (Writer writer = Files.newBufferedWriter(Paths.get(filePath));
     CSVPrinter printer = new CSVPrinter(writer,
             CSVFormat.DEFAULT.builder().setHeader(headers).build())) {""",
        fix=r"""
/** Original behaviour kept: replaces an existing file. Now written safely via a temp file. */
public void writeCsv(String filePath, String[] headers, List<List<String>> rows) {
    writeCsv(filePath, headers, rows, true);
}

/** New: overwrite = false refuses to replace an existing file. */
public void writeCsv(String filePath, String[] headers, List<List<String>> rows, boolean overwrite) {
    ...
    CSVUtils.writeSafely(Paths.get(filePath), overwrite, settings, writer -> { ... });
}""",
    ),
    dict(
        id="CSV-07", sev="Major", file="CSVValidator.java", lines="33-37", method="validateRows",
        title="Row width is never checked against the header",
        issue="Only null is checked, so rows with too many or too few values are written.",
        why="A ragged CSV only fails later, in a different step, with a confusing message.",
        current=r"""
public static void validateRows(List<List<String>> rows) {
    if (rows == null) { throw new CSVException("Rows cannot be null"); }
}""",
        fix=r"""
public static void validateRows(List<List<String>> rows, int headerCount) {   // new overload
    validateRows(rows);
    for (int i = 0; i < rows.size(); i++) {
        validateRow(rows.get(i), headerCount, i);     // ROW_WIDTH_MISMATCH with row number
    }
}""",
    ),
    dict(
        id="CSV-08", sev="Major", file="CSVManager.java", lines="137-145", method="appendRow",
        title="Append can merge into the last line; no width check",
        issue="If the file has no trailing newline, the new row joins the last line. A missing file gives "
              "a wrapped " + c("NoSuchFileException") + ". The row width is not checked.",
        why="The newline case silently corrupts two records.",
        current=r"""
try (Writer writer = Files.newBufferedWriter(Paths.get(filePath),
        java.nio.file.StandardOpenOption.APPEND);
     CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT)) {
    printer.printRecord(row);
}""",
        fix=r"""
Path file = CSVValidator.validateReadableFile(filePath);           // FILE_NOT_FOUND
List<String> headers = CSVUtils.readHeaders(file, settings);
CSVValidator.validateRows(rows, headers.size());
boolean newLineNeeded = !CSVUtils.endsWithNewLine(file);
...
if (newLineNeeded) {
    printer.println();
}""",
    ),
    dict(
        id="CSV-09", sev="Major", file="CSVManager.java, CSVUtils.java",
        lines="Mgr 119, 143, 165-171, 222-227; Utils 22-27, 53-56", method="all",
        title="CSVFormat.DEFAULT hardcoded in six places",
        issue="The format is rebuilt inline each time. " + c("updateCell") + " and " + c("deleteRow") +
              " copy the body of " + c("loadParser") + ".",
        why="Pipe or semicolon files, LF line endings and other encodings are impossible, and a fix in one "
            "copy is missed in the others.",
        current=r"""
CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
        .build().parse(reader);""",
        fix=r"""
public CSVManager() { this(CsvSettings.DEFAULT); }          // same format as today

public CSVManager(CsvSettings settings) { this.settings = settings; }

new CSVManager(CsvSettings.builder().delimiter('|').lineEnding(LineEnding.LF).build());""",
    ),
    dict(
        id="CSV-10", sev="Major", file="CSVUtils.java", lines="21", method="loadParser",
        title="Byte-order mark breaks the first column; charset fixed",
        issue="Files saved from Excel start with a UTF-8 byte-order mark (BOM). The first header becomes "
              + c("\"\\uFEFFTradeId\"") + ", so the column is 'not found'.",
        why="'Column not found' on a column that is visibly in the file is hard to debug. Windows-1252 "
            "files also cannot be read.",
        current=r"""Reader reader = Files.newBufferedReader(csvPath);""",
        fix=r"""
reader = new InputStreamReader(
        BOMInputStream.builder().setPath(csvPath).get(), settings.charset());
return settings.readFormat().parse(reader);""",
    ),
    dict(
        id="CSV-11", sev="Major", file="data/CSVReader.java (existing)", lines="19, 23-24, 34",
        method="csvToHashMap",
        title="Second CSV reader in the framework with known defects",
        issue="It splits on a comma, silently drops rows of a different width, and swallows "
              + c("IOException") + " with " + c("printStackTrace()") + ".",
        why="Two readers give different results for the same file, and a missing file returns an empty "
            "list, which looks like a pass.",
        current=r"""
String[] values = line.split(",");
if (values.length == headers.length) { ... }   // other rows silently dropped
} catch (IOException e) { e.printStackTrace(); }""",
        fix=r"""
/** @deprecated use {@link com.smbc.raft.core.csv.CSVManager#readCsv(String)} */
@Deprecated
public ArrayList<HashMap> csvToHashMap(String csvLocation) {
    ArrayList<HashMap> result = new ArrayList<>();
    for (Map<String, String> row : new CSVManager().readCsv(csvLocation)) {
        result.add(new HashMap<>(row));
    }
    return result;
}""",
    ),
    dict(
        id="CSV-12", sev="Major", file="src/test/java/.../csv", lines="n/a", method="n/a",
        title="No unit tests in the PR",
        issue="No tests were found for the new package.",
        why="Update and delete rewrite user files, so they need tests before other teams use them.",
        current=r"""// no test class""",
        fix=r"""
// docs/csv-reference/src/test/java/com/smbc/raft/core/csv/CSVManagerTest.java   (30 tests)
// docs/csv-reference/src/test/java/.../csv/export/CsvExporterTest.java           (34 tests)
mvn test -Dtest=CSVManagerTest,CsvExporterTest""",
    ),
    dict(
        id="CSV-24", sev="Major", file="pom.xml", lines="133-135 (commons-io)", method="dependencies",
        title="commons-csv needs a newer commons-io than the pom pins",
        issue="The pom pins commons-io 2.15.1. commons-csv 1.14.1 is built against 2.20.0, and Maven keeps "
              "2.15.1 because it is declared directly.",
        why="Reproduced: the code compiles, but the first " + c("CSVFormat.parse(...)") + " fails at runtime "
            "with " + c("NoSuchMethodError: CSVParser$Builder.getReader()") + ". Check the branch with "
            + c("mvn dependency:tree -Dincludes=commons-io") + ".",
        current=r"""
<artifactId>commons-io</artifactId>
<version>2.15.1</version>""",
        fix=r"""
<artifactId>commons-io</artifactId>
<version>2.20.0</version>          <!-- required by commons-csv 1.14.x and POI 5.4.x -->""",
    ),
    dict(
        id="CSV-13", sev="Minor", file="CSVManager.java", lines="203-206, 250-253",
        method="updateCell, deleteRow",
        title="catch (Exception) re-wraps our own CSVException",
        issue="'Row number out of bounds' is caught and re-thrown as 'Failed to update CSV'.",
        why="Test reports show only the top message, which is now generic.",
        current=r"""
} catch (Exception e) {
    CSVUtils.deleteTempFile(tempFile);
    throw new CSVException("Failed to update CSV", e);
}""",
        fix=r"""
// writeSafely deletes the temp file in finally, re-throws CSVException unchanged
// and wraps only IOException, so no catch block is needed in CSVManager.""",
    ),
    dict(
        id="CSV-14", sev="Minor", file="CSVManager.java",
        lines="30, 36, 42, 54, 59, 77, 94, 105, 129, 149, 183, 205, 252", method="all",
        title="Error messages have no file path or row count",
        issue="'Failed to read row' or 'Row number out of bounds : 12' do not say which file or how many "
              "rows it has.",
        why="With 30 scenarios in parallel, the report cannot show which file failed.",
        current=r"""throw new CSVException("Row number out of bounds : " + rowNumber);""",
        fix=r"""
throw new CSVException(ErrorCode.ROW_OUT_OF_BOUNDS,
        "Row " + rowNumber + " out of bounds (data rows = " + rowCount + ") in " + file);""",
    ),
    dict(
        id="CSV-15", sev="Minor", file="CSVManager.java", lines="20, 45, 154, 211", method="row methods",
        title="Row index base is not documented",
        issue=c("rowNumber") + " is 0-based and excludes the header, but nothing says so.",
        why="Testers count Excel rows, where the first data row is row 2.",
        current=r"""public String readCell(String filePath, int rowNumber, String columnName) {""",
        fix=r"""
/** Row numbers are 0-based and exclude the header (0 = first data row = Excel row 2). */
public class CSVManager {""",
    ),
    dict(
        id="CSV-16", sev="Minor", file="CSVUtils.java", lines="37-40", method="replaceOriginalFile",
        title="Move is not atomic",
        issue=c("REPLACE_EXISTING") + " alone can expose a partly replaced file to a parallel reader.",
        why="With an atomic move, readers see either the old file or the new one.",
        current=r"""Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING);""",
        fix=r"""
try {
    Files.move(tempFile, originalFile, REPLACE_EXISTING, ATOMIC_MOVE);
} catch (AtomicMoveNotSupportedException e) {
    Files.move(tempFile, originalFile, REPLACE_EXISTING);
}""",
    ),
    dict(
        id="CSV-17", sev="Minor", file="CSVUtils.java", lines="59-64", method="deleteTempFile",
        title="Exception swallowed with no log",
        issue="A failed temp-file delete is ignored.",
        why="Leftover temp files pile up on shared CI agents with no trace.",
        current=r"""} catch (IOException ignored) { }""",
        fix=r"""} catch (IOException e) { LOG.warn("Could not delete temp file {}", tempFile, e); }""",
    ),
    dict(
        id="CSV-18", sev="Minor", file="CSVValidator.java", lines="9-13", method="validateFilePath",
        title="Read paths are not checked for existence",
        issue="A missing file shows up as a wrapped " + c("NoSuchFileException") + ".",
        why="'File not found' is the most common failure and should say so.",
        current=r"""if (filePath == null || filePath.trim().isEmpty()) { ... }""",
        fix=r"""
public static Path validateReadableFile(String filePath) {      // new
    validateFilePath(filePath);
    Path file = Paths.get(filePath);
    if (!Files.isRegularFile(file)) {
        throw new CSVException(ErrorCode.FILE_NOT_FOUND,
                "CSV file not found: " + file.toAbsolutePath());
    }
    ...
}""",
    ),
    dict(
        id="CSV-19", sev="Minor", file="CSVValidator.java", lines="27-31", method="validateHeaders",
        title="Blank and duplicate headers are accepted",
        issue="Only null or empty arrays are rejected.",
        why="With duplicate headers, " + c("CSVRecord.toMap()") + " silently drops a column.",
        current=r"""if (headers == null || headers.length == 0) { ... }""",
        fix=r"""
if (!seen.add(header)) {
    throw new CSVException(ErrorCode.INVALID_INPUT, "Duplicate header: " + header);
}
// Reading: CsvSettings.readFormat() sets DuplicateHeaderMode.DISALLOW""",
    ),
    dict(
        id="CSV-20", sev="Minor", file="CSVException.java", lines="3-6", method="constructors",
        title="No error code for callers to branch on",
        issue="Callers can only inspect the message text.",
        why="Steps that expect a failure would have to match strings. An enum code is stable.",
        current=r"""public CSVException(String message) { super(message); }""",
        fix=r"""
public enum ErrorCode { GENERAL, INVALID_INPUT, FILE_NOT_FOUND, ... }

public CSVException(String message) { this(ErrorCode.GENERAL, message); }   // unchanged use
public CSVException(ErrorCode code, String message) { ... }                 // new
public ErrorCode getCode() { return code; }""",
    ),
    dict(
        id="CSV-21", sev="Minor", file="CSVManager.java, CSVUtils.java",
        lines="Mgr 122, 170, 226; Utils 26, 56", method="format builders",
        title="Deprecated Builder.build()",
        issue="The IDE underlines " + c(".build()") + ". It is deprecated from commons-csv 1.12.",
        why="This removes compiler warnings and avoids a break on a future upgrade.",
        current=r""".build()""",
        fix=r""".get()     // commons-csv 1.12 or later""",
    ),
    dict(
        id="CSV-22", sev="Nit", file="CSVManager.java", lines="all public methods", method="all",
        title="Path overloads (optional)",
        issue="Only " + c("String filePath") + " is accepted.",
        why="Most RAFT code already holds a " + c("Path") + ".",
        current=r"""public Map<String, String> readRow(String filePath, int rowNumber)""",
        fix=r"""
public Map<String, String> readRow(Path file, int rowNumber) {
    return readRow(file.toString(), rowNumber);
}""",
    ),
    dict(
        id="CSV-23", sev="Nit", file="CSVUtils.java", lines="34, 49, 59", method="helpers",
        title="Document which helpers are public API",
        issue=c("replaceOriginalFile") + ", " + c("createPrinter") + " and " + c("deleteTempFile") +
              " are public but undocumented.",
        why="The CSV exporter now reuses them, so they are a contract. Internal helpers such as "
            + c("requireColumn") + " stay package-private.",
        current=r"""public static void deleteTempFile(Path tempFile) {""",
        fix=r"""
/** Original signature. Failures are now logged instead of silently ignored. */
public static void deleteTempFile(Path tempFile) {""",
    ),
]

doc.page_break()
doc.h1("Part A. PR review comments")
doc.p("Overall: a good start. Validation is separated out, try-with-resources is used, and update and "
      "delete already go through a temp file. Before merge there are two blockers. " + c("updateCell") +
      " silently does nothing for an unknown column. The fixed temp-file name also breaks parallel runs. "
      "The major items cover memory use, safe writes, hardcoded format settings, missing tests and a "
      "commons-io version clash that breaks parsing at runtime. Part B contains the complete fixed code.")
doc.note("Line numbers come from the PR branch as shown in the IDE screenshots of 03 Nov 2026. "
         "'Current code' is copied from those screenshots.")

counts = {}
for cm in COMMENTS:
    counts[cm["sev"]] = counts.get(cm["sev"], 0) + 1
doc.table([["Severity", "Count", "Meaning"],
           ["Blocker", str(counts["Blocker"]), "Must be fixed before merge. Wrong results or data loss."],
           ["Major", str(counts["Major"]), "Should be fixed in this PR."],
           ["Minor", str(counts["Minor"]), "Fix in this PR if cheap."],
           ["Nit", str(counts["Nit"]), "Optional."]], [60, 45, 405], colour_col=0)
doc.table([["ID", "Severity", "File", "Lines", "Title"]] +
          [[cm["id"], cm["sev"], cm["file"], cm["lines"], cm["title"]] for cm in COMMENTS],
          [44, 50, 120, 96, 200], colour_col=1)


def meta_table(cm):
    data = [[Paragraph(h, CELL_HEAD) for h in ["ID", "Severity", "File", "Lines", "Method"]],
            [Paragraph(v, CELL_HEAD if i == 1 else CELL)
             for i, v in enumerate([cm["id"], cm["sev"], cm["file"], cm["lines"], cm["method"]])]]
    t = Table(data, colWidths=[46, 50, 130, 120, 164])
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), NAVY),
        ("BACKGROUND", (1, 1), (1, 1), SEVERITY_COLOURS[cm["sev"]]),
        ("GRID", (0, 0), (-1, -1), 0.5, colors.HexColor("#CCCCCC")),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("TOPPADDING", (0, 0), (-1, -1), 3),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3),
    ]))
    return t


doc.page_break()
for cm in COMMENTS:
    doc.keep([
        Paragraph(f"{cm['id']} &nbsp; {cm['title']}", H2),
        meta_table(cm),
        Paragraph("<b>Issue.</b> " + cm["issue"], BODY),
        Paragraph("<b>Reason.</b> " + cm["why"], BODY),
        Paragraph("<b>Current code</b>", BODY),
        Preformatted(cm["current"].strip("\n"), CODE),
    ])
    doc.p("<b>Suggested change</b>")
    doc.code(cm["fix"])
    doc.rule()

# =====================================================================================
# Part B - improved existing classes
# =====================================================================================
doc.page_break()
doc.h1("Part B. Improved existing classes")
doc.p("The four classes from the PR stay in " + c("com.smbc.raft.core.csv") + ". One small class is added: "
      + c("CsvSettings") + ", which holds the format settings. Every original public method keeps its "
      "signature, so existing callers compile unchanged.")

doc.h2("Backward compatibility")
doc.table([
    ["Original method", "Signature", "Behaviour now"],
    [c("new CSVManager()"), "Unchanged", "Same format as today: comma, double quote, CRLF, UTF-8"],
    [c("readCell, readRow, readCsv"), "Unchanged", "Streamed. BOM skipped. Errors carry a code. "
     + c("readCell") + " returns null for a short row instead of throwing."],
    [c("findRowsByColumnValue"), "Unchanged", "Null value is safe. Unknown column always reported."],
    [c("writeCsv(path, headers, rows)"), "Unchanged", "Still overwrites. Now via temp file and atomic move, "
     "creates folders, and rejects ragged rows."],
    [c("appendRow"), "Unchanged", "Adds a missing newline first. Checks the row width. A missing file "
     "gives FILE_NOT_FOUND."],
    [c("updateCell, deleteRow"), "Unchanged", "Unknown column is now an error. On any failure the original "
     "file is untouched."],
    [c("CSVUtils.loadParser(Path)"), "Unchanged", "BOM skipped. Duplicate headers rejected."],
    [c("CSVUtils.createPrinter(Writer, List)"), "Unchanged", "Same output as today"],
    [c("replaceOriginalFile, deleteTempFile"), "Unchanged", "Atomic move. Delete failures logged."],
    [c("CSVValidator") + " methods", "Unchanged", c("validateHeaders") + " also rejects blank and "
     "duplicate names."],
    [c("new CSVException(message)"), "Unchanged", c("getCode()") + " returns GENERAL"],
], [150, 60, 300])
doc.note("Intentional behaviour changes for the PR description: unknown column in updateCell now fails, "
         "ragged rows in writeCsv and appendRow now fail, duplicate headers now fail on read, and "
         "readCell returns null for a missing trailing cell.")

doc.h2("New flexibility")
doc.table([
    ["Class", "Addition", "Use"],
    [c("CsvSettings"), c("delimiter, quote, lineEnding, encoding, nullValue, writeBom"),
     "Pipe or semicolon files, LF, Windows-1252, Excel-friendly BOM"],
    [c("CsvSettings"), c("trimValues, ignoreHeaderCase, ignoreEmptyLines, commentMarker"),
     "Messy files: padded values, " + c("CCY") + " versus " + c("Ccy") + ", '#' comment lines"],
    [c("CSVManager"), c("new CSVManager(settings)"), "Any of the settings above"],
    [c("CSVManager"), c("getHeaders, readColumn, countRows"), "Quick assertions"],
    [c("CSVManager"), c("forEachRow(path, action)"), "Large files without loading them"],
    [c("CSVManager"), c("findRows(path, predicate)"), "Any condition across several columns"],
    [c("CSVManager"), c("updateCells(path, where, column, value)"), "Bulk update. Returns the count."],
    [c("CSVManager"), c("deleteRows(path, where)"), "Bulk delete. Returns the count."],
    [c("CSVManager"), c("appendRows, writeCsv(..., overwrite)"), "Batch append. Refuse overwrite."],
    [c("CSVUtils"), c("loadParser(path, settings), createPrinter(writer, headers, settings)"),
     "Settings-aware read and write"],
    [c("CSVUtils"), c("writeSafely(target, overwrite, settings, action)"),
     "Unique temp file, then atomic move. Shared with the exporter."],
    [c("CSVValidator"), c("validateReadableFile, validateRows(rows, n), validateRow"),
     "FILE_NOT_FOUND and ROW_WIDTH_MISMATCH with clear messages"],
    [c("CSVException"), c("ErrorCode, getCode()"), "Tests assert on codes, not message text"],
], [80, 220, 210])
doc.code(r"""
CSVManager pipe = new CSVManager(CsvSettings.builder()
        .delimiter('|').lineEnding(CsvSettings.LineEnding.LF)
        .ignoreHeaderCase(true).trimValues(true).commentMarker('#').build());

List<Map<String, String>> big = csv.findRows(file, r -> "USD".equals(r.get("Ccy"))
        && new BigDecimal(r.get("Amount")).compareTo(BigDecimal.TEN) > 0);
int changed = csv.updateCells(file, r -> "PENDING".equals(r.get("Status")), "Status", "DONE");
int removed = csv.deleteRows(file, r -> r.get("TradeId").isBlank());
csv.forEachRow(file, row -> evidence.add(row.get("UTI")));      // streams, any size
""")

for name, parts in [("CSVException.java", ("CSVException.java",)),
                    ("CsvSettings.java (new)", ("CsvSettings.java",)),
                    ("CSVUtils.java", ("CSVUtils.java",)),
                    ("CSVValidator.java", ("CSVValidator.java",)),
                    ("CSVManager.java", ("CSVManager.java",))]:
    doc.filepath("src/main/java/com/smbc/raft/core/csv/" + name)
    doc.code(java(*parts))

# =====================================================================================
# Part C - CSV export
# =====================================================================================
doc.page_break()
doc.h1("Part C. CSV export feature")
doc.p("<b>Requirement.</b> Convert a List, Set, Map, 2D array, .json, .xml, .xlsx or .xls file to a .csv "
      "file. Headers, column order, missing fields and record path must be configurable. Nested data must "
      "be flattened, and arrays, repeating tags and XML attributes handled. Delimiter, escaping, encoding, "
      "line endings and null values must be configurable. Leading zeros, numbers and dates must not "
      "change, and the row count must match. Invalid input needs a clear error, with fail or skip mode. "
      "XML parsing, CSV injection and file writes must be safe. POJOs are out of scope.")

def boxed(text, width=84):
    """Pads every '| ...' line so the right-hand border lines up."""
    out = []
    for line in text.strip("\n").splitlines():
        if line.startswith("| "):
            body = line.rstrip()[2:].rstrip("|").rstrip()
            line = "| " + body.ljust(width - 4) + " |"
        elif line.startswith("+---"):
            line = "+" + "-" * (width - 2) + "+"
        out.append(line)
    return "\n".join(out)


doc.h2("Design")
doc.code(boxed(r"""
 CALLER
   Input.of(List | Set | Map | Object[][])  |  Input.file(.json .xml .xlsx .xls)
   + ExportOptions (code or JSON profile)              target: output.csv
            |
            v
+--------------------------------------------------------------------------+
| CsvExporter                                              [NEW]           |
| 1 VALIDATE  target ............... CSVValidator.validateFilePath() [EXISTING]
| 2 OPEN      CSVUtils.writeSafely(): unique temp file + encoding + BOM     |
|             CSVUtils.createPrinter(writer, headers, settings) [NEW OVERLOAD]
+-------------------+-----------------------------------+------------------+
                    |                                   |
      LOAD PATH                                 STREAM PATH
      List, Set, Map, 2D array,                 .xlsx (any size), .xls
      .json, .xml (max 100 MB)                          |
                    |                           ExcelReader [NEW]
      SourceParser [NEW]                        sheet + header row, plain
      JSON: exact decimals, no duplicate keys   numbers, ISO dates and times,
      XML : no DTD/XXE, @attr, #text, depth     saved formula results,
                    |                           error cells and wide rows
      3 ROWS     eight shape rules              rejected, blank rows skipped
      4 FLATTEN  a.b, arrays JOIN or [i]                |
      5 COLUMNS  order, rename, max 1,000       columns = header row
                    +-----------------+-----------------+
                                      v
| 6 RENDER   null text, 00123 kept, plain numbers, dates, injection guard  |
| 7 ERRORS   FAIL_FAST | SKIP_AND_REPORT .............. CSVException [EXISTING]
| 8 WRITE    each row printed as soon as it is ready                       |
| 9 MOVE     CSVUtils.replaceOriginalFile() / deleteTempFile()  [EXISTING] |
+-------------------------------------+------------------------------------+
                                      v
                        output.csv + ExportResult
             (input = written + skipped, columns, RecordError list)
"""))
doc.table([
    ["File", "Visibility", "Responsibility"],
    [c("CsvExporter"), "public", "Entry point. Input types, shape rules, flattening, rendering, errors, "
     "CSV writing."],
    [c("ExportOptions"), "public", "Every setting with a default. Built in code or loaded from JSON."],
    [c("ExportResult"), "public", "Counts, columns, skipped records with index, code and message."],
    [c("SourceParser"), "package", ".json and .xml files to Maps and Lists, with the safety limits."],
    [c("ExcelReader"), "package", ".xlsx streamed and .xls loaded, plus the Excel value rules."],
], [100, 60, 350])

doc.h2("Supported inputs")
doc.table([
    ["Input", "Rule", "Example output"],
    ["List of Maps", "Each Map is a row. Keys are headers in first-seen order.",
     c("id,amount,ccy / 00123,1500.50,USD / 00456,,EUR")],
    ["List of Lists", "Each inner List is a row. Headers come from the first row or from "
     + c("columns") + ".", c("id,amount / 00123,10")],
    ["Map of Lists", "Each key is a column. Item i of each list is row i.",
     c("id,ccy / 00123,USD / 00456,EUR")],
    ["Map of Maps", "Each inner Map is a row. The outer key goes in " + c("keyColumn") + ".",
     c("key,ccy,amount / T1,USD,10")],
    ["Simple Map", "One row by default, or two columns with " + c("shape = KEY_VALUE") + ".",
     c("id,ccy / 00123,USD") + " or " + c("key,value / id,00123")],
    ["Simple List or Set", "One column named " + c("valueColumn") + ". One value per row.",
     c("value / 00123 / 00456")],
    ["Set of Maps", "Same as List of Maps", c("id,ccy / 00123,USD")],
    ["String[][], Object[][]", "Same as List of Lists", c("id,ccy / 00123,USD")],
    [".json", "Parsed, then the same rules apply. " + c("recordPath") + " picks the records.",
     c("id,party.lei,tags / 00123,549,fx|spot")],
    [".xml", "Attributes " + c("@name") + ", text " + c("#text") + ", repeats become lists",
     c("TradeId,Ccy,Leg / T1,USD,A|B")],
    [".xlsx, .xls", "Header row gives the columns. .xlsx is streamed.", c("Id,Amount / 00123,1500.50")],
], [90, 220, 200])
doc.note("Order: pass a LinkedHashMap, LinkedHashSet or TreeSet when order matters. A HashSet keeps the "
         "right row count but changes row order between runs. In a one-column file an empty value is "
         "written as \"\", so CSV readers do not drop the row.")

doc.h2("Excel value rules")
doc.table([
    ["Excel cell", "CSV value", "Why"],
    ["123 formatted 00000", c("00123"), "Leading-zero formats keep their zeros"],
    ["1500.5 formatted 0.00", c("1500.50"), "Decimal places from the format are kept"],
    ["$1,500.50 currency", c("1500.50"), "PLAIN removes symbols and separators. DISPLAYED keeps them."],
    ["1,234,567 thousands", c("1234567"), "Same"],
    ["12.5% percent", c("0.125"), "The stored number, not the display"],
    ["(1,500.50) accounting negative", c("-1500.50"), "Sign kept, brackets removed"],
    ["Date shown 3/11/26", c("2026-11-03"), "ISO, or " + c("datePattern")],
    ["Time-only 14:24", c("14:24"), "Not 1899-12-31T14:24"],
    ["12345678901234 General", c("12345678901234"), "Never E notation"],
    ["Formula =B2*2", c("3001"), "Result saved in the file. Nothing is recalculated."],
    ["#N/A, #DIV/0!", "Record rejected", "UNSUPPORTED_VALUE, with the Excel row number"],
    ["Value beyond the last header", "Record rejected", "ROW_WIDTH_MISMATCH"],
    ["Text =cmd", c("'=cmd"), "CSV injection guard"],
    ["Blank row", "Skipped", "Not counted as a record"],
], [150, 100, 260])

doc.h2("Options reference")
doc.table([
    ["Option", "Default", "Purpose"],
    [c("settings"), "CsvSettings.DEFAULT", "Delimiter, quote, line ending, encoding, null text, BOM"],
    [c("overwrite"), "false", "Refuse to replace an existing output file"],
    [c("writeHeader"), "true", "Write the header line"],
    [c("shape"), "AUTO", "Force LIST_OF_MAPS, LIST_OF_LISTS, SIMPLE_LIST, MAP_OF_MAPS, MAP_OF_LISTS, "
     "SINGLE_ROW or KEY_VALUE"],
    [c("recordPath"), "\"\"", "Dot path to the records, for example " + c("data.trades") +
     ". XML paths start below the root."],
    [c("columns"), "[]", "Column selection and order. Empty means discover."],
    [c("headers"), "{}", "Display name per column"],
    [c("firstRowIsHeader"), "true", "List of Lists and 2D arrays"],
    [c("keyColumn") + ", " + c("valueColumn"), "key, value", "Map of Maps ID column, simple List column, "
     "KEY_VALUE columns"],
    [c("missingField"), "EMPTY", "EMPTY writes an empty cell. FAIL rejects the record."],
    [c("maxColumns"), "1000", "Guard against huge flattened arrays"],
    [c("nestedSeparator"), "\".\"", "Joins nested keys"],
    [c("arrayMode") + ", " + c("arrayJoin"), "JOIN, \"|\"", "JOIN puts simple arrays in one cell. INDEX "
     "gives " + c("tags[0]") + "."],
    [c("attributePrefix") + ", " + c("textKey"), "@, #text", "XML attribute and text keys"],
    [c("forceList"), "[]", "XML elements always treated as repeating"],
    [c("maxXmlDepth"), "100", "XML nesting limit"],
    [c("excelSheet") + ", " + c("excelHeaderRow"), "first sheet, 0", "Excel sheet and 0-based header row"],
    [c("excelNumbers"), "PLAIN", "PLAIN or DISPLAYED for currency, thousands and percent"],
    [c("datePattern"), "null", "ISO-8601 when not set"],
    [c("errorMode"), "FAIL_FAST", "FAIL_FAST or SKIP_AND_REPORT"],
    [c("strictRowCount"), "true", "Fail if input does not equal written plus skipped"],
    [c("injectionMode"), "ESCAPE", "ESCAPE, REJECT or OFF"],
    [c("maxInputMegabytes"), "100", "Size limit for .json and .xml"],
], [130, 90, 290])

doc.h2("Usage")
doc.code(r"""
CsvExporter exporter = new CsvExporter();

// Collections and arrays
exporter.toFile(Input.of(listOfMaps), Path.of("target/evidence/trades.csv"), ExportOptions.defaults());
exporter.toFile(Input.of(new String[][]{{"id", "ccy"}, {"00123", "USD"}}), out, options);
exporter.toFile(Input.of(simpleMap), out, options.toBuilder().shape(Shape.KEY_VALUE).build());

// Files: type picked from the extension
ExportOptions profile = ExportOptions.fromJson(Path.of("src/test/resources/csv-profiles/trades.json"));
ExportResult result = exporter.toFile(Input.file(Path.of("data/trades.xlsx")), out, profile);
Assert.assertTrue(result.summary() + " " + result.skipped(), result.isComplete());
""")
doc.filepath("src/test/resources/csv-profiles/trades.json")
doc.code(r"""
{
  "excelSheet": "Trades",
  "columns": ["Id", "Amount", "TradeDate"],
  "headers": {"Id": "TradeId"},
  "datePattern": "dd/MM/yyyy",
  "errorMode": "SKIP_AND_REPORT",
  "overwrite": true,
  "settings": {"delimiter": ",", "lineEnding": "LF", "encoding": "UTF-8", "nullValue": ""}
}
""")

doc.h2("Error codes")
doc.table([
    ["Code", "Raised when", "Skip mode"],
    ["INVALID_INPUT", "Null input, bad options file, header problems, size or column limits", "Throws"],
    ["UNSUPPORTED_INPUT", "File extension is not .json, .xml, .xlsx or .xls", "Throws"],
    ["FILE_NOT_FOUND / FILE_EXISTS", "Input missing, or target exists with overwrite = false", "Throws"],
    ["PARSE_ERROR", "Malformed JSON, XML or Excel, XXE attempt, too deep", "Throws"],
    ["RECORD_PATH_NOT_FOUND", "Record path segment missing", "Throws"],
    ["COLUMN_NOT_FOUND", "Configured column missing from the Excel header", "Throws"],
    ["UNSUPPORTED_SHAPE", "Whole input not supported, or one item of the wrong type", "Item skipped"],
    ["ROW_WIDTH_MISMATCH", "Row longer or shorter than the header", "Skipped"],
    ["MISSING_FIELD", "Column missing and missingField = FAIL", "Skipped"],
    ["UNSUPPORTED_VALUE", "POJO value, Excel error cell, separator inside a joined array", "Skipped"],
    ["UNSAFE_VALUE", "Formula-like value with injectionMode = REJECT", "Skipped"],
    ["ROW_COUNT_MISMATCH / WRITE_ERROR", "Count check failed, or an I/O failure", "Throws"],
], [150, 280, 80])

for name in ["CsvExporter.java", "ExportOptions.java", "ExportResult.java", "SourceParser.java",
             "ExcelReader.java"]:
    doc.filepath("src/main/java/com/smbc/raft/core/csv/export/" + name)
    doc.code(java("export", name))

# =====================================================================================
# Part D - tests, dependencies, rollout
# =====================================================================================
doc.page_break()
doc.h1("Part D. Tests, dependencies and rollout")
doc.h2("Unit tests")
doc.table([
    ["Test class", "Group", "Tests", "Covers"],
    ["CSVManagerTest", "Original methods", "20", "Reads, BOM, quoting, missing file, unknown column, "
     "out of bounds, write, append, update, delete, parallel writes, duplicate headers"],
    ["CSVManagerTest", "Settings", "3", "Pipe and LF, header case with trim and comments, Windows-1252"],
    ["CSVManagerTest", "New methods", "6", "Headers, column, count, predicate find, bulk append, update "
     "and delete, no-match leaves file bytes unchanged"],
    ["CSVManagerTest", "Compatibility", "1", "Original helper signatures and CSVException constructor"],
    ["CsvExporterTest", "Shapes", "11", "All eight shapes, including KEY_VALUE, Set of Maps and 2D arrays"],
    ["CsvExporterTest", "Edge cases", "11", "Empty, ragged, mixed, POJO, quoting, injection, numbers, "
     "dates, missing field, flatten clashes, column limit"],
    ["CsvExporterTest", "JSON and XML", "5", "Record path, duplicate key, malformed, attributes, "
     "namespaces, XXE, depth and size limits, unsupported file"],
    ["CsvExporterTest", "Output", "2", "Counts, overwrite refusal, JSON profile, typo in profile, no file "
     "or temp file left after failure"],
    ["CsvExporterTest", "Excel", "5", ".xlsx and .xls, sheet, columns, dates, PLAIN and DISPLAYED, time, "
     "error cells, wide rows, header-only and missing header"],
], [85, 80, 35, 310])
doc.code(r"""
# copy docs/csv-reference/src/main and src/test into the project, then:
mvn test -Dtest=CSVManagerTest,CsvExporterTest
""")

doc.h2("pom.xml changes")
doc.code(r"""
<dependency>
    <groupId>org.apache.commons</groupId>
    <artifactId>commons-csv</artifactId>
    <version>1.14.1</version>
</dependency>
<dependency>
    <groupId>commons-io</groupId>
    <artifactId>commons-io</artifactId>
    <version>2.20.0</version>          <!-- was 2.15.1; needed by commons-csv 1.14 and POI 5.4 -->
</dependency>
<dependency>
    <groupId>org.apache.poi</groupId>
    <artifactId>poi-ooxml</artifactId>
    <version>5.4.1</version>           <!-- Excel input; also brings poi for .xls -->
</dependency>
<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-to-slf4j</artifactId>
    <version>2.24.3</version>          <!-- routes POI logging to logback -->
</dependency>
""")
doc.note("Lombok 1.18.28 from the pom supports " + c("@Jacksonized") + " on JDK 17. Building on JDK 21 or "
         "newer needs Lombok 1.18.30 or later.")

doc.h2("Rollout")
doc.bullets([
    "<b>Step 1.</b> Apply Part B to the PR branch and add the pom changes.",
    "<b>Step 2.</b> Add the two test classes and run them.",
    "<b>Step 3.</b> Run the full RAFT regression suite, because commons-io moves from 2.15.1 to 2.20.0.",
    "<b>Step 4.</b> Add the " + c("export") + " package from Part C in the same or a follow-up PR.",
    "<b>Step 5.</b> Deprecate " + c("data/CSVReader") + " (CSV-11).",
    "<b>Step 6.</b> Try the exporter on a few real SMBC files and adjust the profile defaults if needed.",
])

doc.h2("Known limits")
doc.bullets([
    ".json and .xml are read fully into memory, up to " + c("maxInputMegabytes") + ". Only Excel is "
    "streamed.",
    "Excel: merged cells give the value only in the top-left cell. The 1904 date system is not handled. "
    "Formulas saved without a result come out empty. Hidden rows are included. .xlsb is not supported.",
    "Excel's shared-strings table stays in memory, so files with millions of distinct texts use more memory.",
    "Map keys containing a dot cannot be used in " + c("recordPath") + ".",
    "Arrays of objects create indexed columns. Records with different array lengths get empty cells.",
    "The atomic move falls back to a normal replace on file systems that do not support it.",
])

doc.build()
