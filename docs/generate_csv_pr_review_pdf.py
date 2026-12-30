"""
Generates docs/RAFT-Core-CSV-PR-Review-Comments.pdf
Run from repo root: python docs/generate_csv_pr_review_pdf.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from _raft_pdf_kit import PdfDoc, c, Paragraph, BODY, H2, CELL, CELL_HEAD, Table, TableStyle, colors, \
    SEVERITY_COLOURS, Preformatted, CODE, NAVY  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "RAFT-Core-CSV-PR-Review-Comments.pdf")

doc = PdfDoc(
    OUT,
    "RAFT Core - CSV Utility PR Review Comments",
    "Branch feature/csv-handling-utility &nbsp;|&nbsp; package com.smbc.raft.core.csv &nbsp;|&nbsp; "
    "CSVManager, CSVUtils, CSVValidator, CSVException &nbsp;|&nbsp; 03 Nov 2026",
    "RAFT Core - CSV Utility PR Review",
)

# =====================================================================================
# Review comments (line numbers are from the PR branch as shown in the IDE)
# =====================================================================================
COMMENTS = [
    # ------------------------------------------------------------------ Blockers
    dict(
        id="CSV-01", sev="Blocker", file="CSVManager.java", lines="191-197", method="updateCell",
        title="Unknown column is silently ignored",
        issue="If " + c("columnName") + " is not a header, no cell matches the condition. The whole file is "
              "rewritten unchanged and the method returns normally.",
        why="A test step that updates a misspelt column reports success while nothing changed. That is a false "
            "pass in test evidence. " + c("readCell") + " and " + c("findRowsByColumnValue") +
            " already reject unknown columns, so behaviour is also inconsistent.",
        current=r"""
for (String header : parser.getHeaderNames()) {
    if (i == rowNumber && header.equals(columnName)) {
        row.add(newValue);
    } else {
        row.add(record.get(header));
    }
}""",
        fix=r"""
// Once, before the record loop (shared helper in CSVUtils, see Appendix A)
int column = CSVUtils.requireColumn(parser, columnName, originalFile);

// Inside the loop: copy the record and replace one cell by index
List<String> row = new ArrayList<>(record.toList());
if (i == rowNumber) {
    row.set(column, newValue);
}
printer.printRecord(row);""",
    ),
    dict(
        id="CSV-02", sev="Blocker", file="CSVManager.java", lines="161, 217", method="updateCell, deleteRow",
        title="Fixed temp file name collides in parallel runs",
        issue="The temp file is always " + c("filePath + \".tmp\"") + ".",
        why="Two scenarios running in parallel against the same file write to the same temp file and corrupt "
            "each other. A leftover " + c(".tmp") + " from a killed run is silently reused. This happens as "
            "soon as Cucumber scenarios run in parallel.",
        current=r"""
Path originalFile = Paths.get(filePath);
Path tempFile = Paths.get(filePath + ".tmp");""",
        fix=r"""
// Unique temp file in the SAME directory, so the final move stays on one volume.
// Implemented once in SafeFileWriter (Appendix A) and reused by write/update/delete.
Path target = Paths.get(filePath).toAbsolutePath();
Path tempFile = Files.createTempFile(target.getParent(), target.getFileName() + ".", ".tmp");""",
    ),

    # ------------------------------------------------------------------ Majors
    dict(
        id="CSV-03", sev="Major", file="CSVManager.java", lines="27, 51, 69, 90",
        method="readCell, readRow, readCsv, findRowsByColumnValue",
        title="Whole file loaded into memory for every read",
        issue=c("parser.getRecords()") + " materialises every record even when one cell is needed.",
        why="Feed and evidence files can be large. Reading row 2 of a 500k-row file loads all 500k records. "
              "Streaming the parser keeps memory flat and stops early.",
        current=r"""
List<CSVRecord> records = parser.getRecords();
if (rowNumber >= records.size()) {
    throw new CSVException("Row number out of bounds : " + rowNumber);
}
CSVRecord record = records.get(rowNumber);""",
        fix=r"""
CSVRecord record = findRecord(parser, rowNumber, file);   // stops at the target row

private static CSVRecord findRecord(CSVParser parser, int rowNumber, Path file) {
    int count = 0;
    for (CSVRecord record : parser) {
        if (count == rowNumber) {
            return record;
        }
        count++;
    }
    throw new CSVException(ErrorCode.ROW_OUT_OF_BOUNDS,
            "Row " + rowNumber + " out of bounds (data rows = " + count + ") in " + file);
}""",
    ),
    dict(
        id="CSV-04", sev="Major", file="CSVManager.java", lines="92-95", method="findRowsByColumnValue",
        title="Column check runs inside the loop",
        issue="The " + c("isMapped") + " check runs once per record. For a header-only file the loop never "
              "runs, so an unknown column returns an empty list instead of an error.",
        why="An empty result for a wrong column name looks like 'no matching rows'. Tests that assert "
            "'no rows found' pass for the wrong reason.",
        current=r"""
for (CSVRecord record : parser.getRecords()) {
    if (!record.isMapped(columnName)) {
        throw new CSVException("Column not found : " + columnName);
    }
    if (value.equals(record.get(columnName))) {
        results.add(record.toMap());
    }
}""",
        fix=r"""
CSVUtils.requireColumn(parser, columnName, file);          // once, from the header
for (CSVRecord record : parser) {                          // streamed, see CSV-03
    if (Objects.equals(value, record.get(columnName))) {   // null-safe, see CSV-05
        results.add(record.toMap());
    }
}""",
    ),
    dict(
        id="CSV-05", sev="Major", file="CSVManager.java", lines="97", method="findRowsByColumnValue",
        title="NullPointerException when value is null",
        issue=c("value.equals(...)") + " throws when the caller passes " + c("null") + ".",
        why="Steps built from Cucumber data tables can pass null for an empty cell. The caller gets a bare "
            "NPE with no file or column in the message.",
        current=r"""if (value.equals(record.get(columnName))) {""",
        fix=r"""if (Objects.equals(value, record.get(columnName))) {""",
    ),
    dict(
        id="CSV-06", sev="Major", file="CSVManager.java", lines="115-122", method="writeCsv",
        title="Overwrites silently, no parent directories, not atomic",
        issue=c("Files.newBufferedWriter(path)") + " truncates an existing file, fails if the folder is "
              "missing, and leaves a half-written file if a row fails.",
        why="Expected-result files can be destroyed by a typo in the path. A failed write leaves a corrupt "
            "file that the next step reads as valid.",
        current=r"""
try (Writer writer = Files.newBufferedWriter(Paths.get(filePath));
     CSVPrinter printer = new CSVPrinter(writer,
             CSVFormat.DEFAULT.builder().setHeader(headers).build())) {
    for (List<String> row : rows) {
        printer.printRecord(row);
    }
}""",
        fix=r"""
public void writeCsv(String filePath, String[] headers, List<List<String>> rows) {
    writeCsv(filePath, headers, rows, false);
}

public void writeCsv(String filePath, String[] headers, List<List<String>> rows,
                     boolean overwrite) {
    CSVValidator.validateFilePath(filePath);
    CSVValidator.validateHeaders(headers);
    CSVValidator.validateRows(rows, headers.length);            // see CSV-07
    SafeFileWriter.write(Paths.get(filePath), overwrite, settings, writer -> {
        CSVPrinter printer = new CSVPrinter(writer,
                CsvFormats.write(settings, Arrays.asList(headers)));
        for (List<String> row : rows) {
            printer.printRecord(row);
        }
        printer.flush();
        return null;
    });
}""",
    ),
    dict(
        id="CSV-07", sev="Major", file="CSVValidator.java", lines="33-37", method="validateRows",
        title="Row width is never checked against the header",
        issue="Only " + c("rows == null") + " is checked. Rows with more or fewer values than headers are "
              "written as-is.",
        why="A ragged CSV is written without error and only fails later, in a different step, with a "
            "confusing message.",
        current=r"""
public static void validateRows(List<List<String>> rows) {
    if (rows == null) {
        throw new CSVException("Rows cannot be null");
    }
}""",
        fix=r"""
public static void validateRows(List<List<String>> rows, int headerCount) {
    if (rows == null) {
        throw new CSVException(ErrorCode.INVALID_INPUT, "Rows cannot be null");
    }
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
}""",
    ),
    dict(
        id="CSV-08", sev="Major", file="CSVManager.java", lines="137-145", method="appendRow",
        title="Append fails on a missing file and can merge into the last line",
        issue="Three problems. " + c("APPEND") + " without " + c("CREATE") + " throws "
              + c("NoSuchFileException") + ". If the file has no trailing newline, the new row joins the "
              "last line. The row width is not checked against the header.",
        why="Creating the file here would produce a CSV with no header, so failing with a clear message is "
            "correct. The newline case corrupts two records silently, which is the worst outcome.",
        current=r"""
try (Writer writer = Files.newBufferedWriter(Paths.get(filePath),
        java.nio.file.StandardOpenOption.APPEND);
     CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT)) {
    printer.printRecord(row);
}""",
        fix=r"""
public void appendRow(String filePath, List<String> row) {
    Path file = CSVValidator.validateReadableFile(filePath);     // clear FILE_NOT_FOUND
    List<String> headers = CSVUtils.readHeaders(file, settings);
    CSVValidator.validateRow(row, headers.size(), 0);
    try {
        boolean newLineNeeded = !CSVUtils.endsWithNewLine(file);
        try (Writer writer = Files.newBufferedWriter(file, settings.charset(),
                StandardOpenOption.APPEND)) {
            CSVPrinter printer = new CSVPrinter(writer, CsvFormats.write(settings, null));
            if (newLineNeeded) {
                printer.println();
            }
            printer.printRecord(row);
            printer.flush();
        }
    } catch (IOException e) {
        throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to append row to " + file, e);
    }
}""",
    ),
    dict(
        id="CSV-09", sev="Major", file="CSVManager.java, CSVUtils.java",
        lines="Mgr 119, 143, 165-171, 222-227; Utils 22-27, 53-56", method="all",
        title="CSVFormat.DEFAULT hardcoded in six places",
        issue="The format is rebuilt inline each time. " + c("updateCell") + " and " + c("deleteRow") +
              " copy the body of " + c("CSVUtils.loadParser") + " instead of calling it.",
        why="Delimiter, quote, line ending and charset cannot be changed, so pipe-delimited or "
            "semicolon feeds are impossible. A fix in one copy is easily missed in the others.",
        current=r"""
CSVParser parser = CSVFormat.DEFAULT
        .builder()
        .setHeader()
        .setSkipHeaderRecord(true)
        .build()
        .parse(reader);""",
        fix=r"""
// One settings object (Appendix A) injected into CSVManager
private final CsvSettings settings;

public CSVManager() { this(CsvSettings.DEFAULT); }

public CSVManager(CsvSettings settings) {
    this.settings = Objects.requireNonNull(settings, "settings must not be null");
}

// Every read goes through one method, every write through CsvFormats.write(...)
try (CSVParser parser = CSVUtils.loadParser(file, settings)) { ... }""",
    ),
    dict(
        id="CSV-10", sev="Major", file="CSVUtils.java", lines="21", method="loadParser",
        title="Byte-order mark breaks the first column; charset fixed",
        issue="CSV files saved from Excel start with a UTF-8 byte-order mark (BOM). The first header becomes "
              + c("\"\\uFEFFTradeId\"") + ", so " + c("isMapped(\"TradeId\")") + " is false.",
        why="'Column not found' on a column that is visibly in the file is a common, hard-to-debug failure. "
            "Windows-1252 feeds also cannot be read.",
        current=r"""
Reader reader = Files.newBufferedReader(csvPath);
return CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build()
        .parse(reader);""",
        fix=r"""
public static CSVParser loadParser(Path csvPath, CsvSettings settings) {
    Reader reader = null;
    try {
        // commons-io 2.15.1 is already in the pom; BOM is detected and skipped
        reader = new InputStreamReader(
                BOMInputStream.builder().setPath(csvPath).get(), settings.charset());
        return CsvFormats.read(settings).parse(reader);
    } catch (IOException e) {
        IOUtils.closeQuietly(reader);
        throw new CSVException(ErrorCode.READ_ERROR, "Unable to read CSV file: " + csvPath, e);
    }
}""",
    ),
    dict(
        id="CSV-11", sev="Major", file="data/CSVReader.java (existing)", lines="19, 23-24, 34",
        method="csvToHashMap",
        title="Second CSV reader in the framework with known defects",
        issue="The older reader splits on " + c("\",\"") + ", silently drops rows whose width differs, and "
              "swallows " + c("IOException") + " with " + c("printStackTrace()") + ".",
        why="Two readers give different results for the same file. Any quoted value that contains a comma "
            "is split wrongly, and a missing file returns an empty list, which looks like a pass.",
        current=r"""
String[] headers = headerLine.split(",");
...
String[] values = line.split(",");
if (values.length == headers.length) { ... }   // other rows silently dropped
...
} catch (IOException e) {
    e.printStackTrace();                         // caller gets an empty list
}""",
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
        why="Update and delete rewrite user files. They need tests before other teams depend on them. "
            "Appendix C lists the minimum cases.",
        current=r"""// no test class""",
        fix=r"""
// src/test/java/com/smbc/raft/core/csv/CSVManagerTest.java
// Use @TempDir (JUnit 5) or Files.createTempDirectory (TestNG) for every test file.
// Cover the cases listed in Appendix C.""",
    ),

    dict(
        id="CSV-24", sev="Major", file="pom.xml", lines="133-135 (commons-io)", method="dependencies",
        title="commons-csv needs a newer commons-io than the pom pins",
        issue="The pom pins " + c("commons-io 2.15.1") + ". commons-csv 1.14.1 is built against "
              "commons-io 2.20.0. Maven's nearest-wins rule keeps 2.15.1 because it is declared directly.",
        why="This was reproduced while verifying these comments. The code compiles, but the first "
            + c("CSVFormat.parse(...)") + " call fails at runtime with " +
            c("NoSuchMethodError: CSVParser$Builder.getReader()") + ". With commons-io 2.20.0 all "
            "read, write, update and delete checks pass. Please check which commons-csv version the "
            "branch adds and run " + c("mvn dependency:tree -Dincludes=commons-io") + ".",
        current=r"""
<dependency>
    <groupId>commons-io</groupId>
    <artifactId>commons-io</artifactId>
    <version>2.15.1</version>
</dependency>""",
        fix=r"""
<dependency>
    <groupId>org.apache.commons</groupId>
    <artifactId>commons-csv</artifactId>
    <version>1.14.1</version>          <!-- brings commons-codec transitively -->
</dependency>
<dependency>
    <groupId>commons-io</groupId>
    <artifactId>commons-io</artifactId>
    <version>2.20.0</version>          <!-- required by commons-csv 1.14.x -->
</dependency>""",
    ),

    # ------------------------------------------------------------------ Minors
    dict(
        id="CSV-13", sev="Minor", file="CSVManager.java", lines="203-206, 250-253",
        method="updateCell, deleteRow",
        title="catch (Exception) re-wraps our own CSVException",
        issue="The 'Row number out of bounds' " + c("CSVException") + " is caught and wrapped as "
              "'Failed to update CSV', so the real reason is hidden in the cause.",
        why="Test reports show only the top message, which is now generic.",
        current=r"""
} catch (Exception e) {
    CSVUtils.deleteTempFile(tempFile);
    throw new CSVException("Failed to update CSV", e);
}""",
        fix=r"""
// Simplest: move update/delete onto SafeFileWriter (Appendix B). It deletes the temp file
// in a finally block, rethrows CSVException unchanged and wraps only IOException.
// If you keep the current structure instead:
} catch (CSVException e) {
    CSVUtils.deleteTempFile(tempFile);
    throw e;
} catch (Exception e) {
    CSVUtils.deleteTempFile(tempFile);
    throw new CSVException(ErrorCode.WRITE_ERROR,
            "Failed to update row " + rowNumber + " in " + filePath, e);
}""",
    ),
    dict(
        id="CSV-14", sev="Minor", file="CSVManager.java",
        lines="30, 36, 42, 54, 59, 77, 94, 105, 129, 149, 183, 205, 252", method="all",
        title="Error messages have no file path or row count",
        issue="Messages such as 'Failed to read row' or 'Row number out of bounds : 12' do not say "
              "which file, or how many rows the file has.",
        why="When 30 scenarios run in parallel, the report cannot show which file failed.",
        current=r"""throw new CSVException("Row number out of bounds : " + rowNumber);""",
        fix=r"""
throw new CSVException(ErrorCode.ROW_OUT_OF_BOUNDS,
        "Row " + rowNumber + " out of bounds (data rows = " + count + ") in " + file);""",
    ),
    dict(
        id="CSV-15", sev="Minor", file="CSVManager.java", lines="20, 45, 154, 211",
        method="readCell, readRow, updateCell, deleteRow",
        title="Row index base is not documented",
        issue=c("rowNumber") + " is 0-based and excludes the header, but nothing says so.",
        why="Testers count Excel rows, where the first data row is row 2. Off-by-one errors are likely.",
        current=r"""public String readCell(String filePath, int rowNumber, String columnName) {""",
        fix=r"""
/**
 * @param rowNumber 0-based index of the data row; the header row is not counted
 *                  (0 = first row after the header, i.e. Excel row 2)
 */
public String readCell(String filePath, int rowNumber, String columnName) {""",
    ),
    dict(
        id="CSV-16", sev="Minor", file="CSVUtils.java", lines="37-40", method="replaceOriginalFile",
        title="Move is not atomic",
        issue=c("REPLACE_EXISTING") + " alone can expose a partly replaced file to a parallel reader on "
              "some file systems.",
        why="An atomic move means readers always see either the old file or the new one.",
        current=r"""Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING);""",
        fix=r"""
try {
    Files.move(tempFile, originalFile,
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
} catch (AtomicMoveNotSupportedException e) {
    Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING);
}""",
    ),
    dict(
        id="CSV-17", sev="Minor", file="CSVUtils.java", lines="59-64", method="deleteTempFile",
        title="Exception swallowed with no log",
        issue="A failed temp-file delete is ignored completely.",
        why="Leftover temp files accumulate on shared CI agents with no trace of why.",
        current=r"""
try {
    Files.deleteIfExists(tempFile);
} catch (IOException ignored) {
}""",
        fix=r"""
private static final Logger LOG = LoggerFactory.getLogger(CSVUtils.class);   // slf4j in pom
...
} catch (IOException e) {
    LOG.warn("Could not delete temp file {}", tempFile, e);
}""",
    ),
    dict(
        id="CSV-18", sev="Minor", file="CSVValidator.java", lines="9-13", method="validateFilePath",
        title="Read paths are not checked for existence",
        issue="Only null or blank is checked. A missing file surfaces as a wrapped "
              + c("NoSuchFileException") + " with the message 'Unable to read CSV file'.",
        why="'File not found' is the most common failure, and it should say so directly.",
        current=r"""
public static void validateFilePath(String filePath) {
    if (filePath == null || filePath.trim().isEmpty()) {
        throw new CSVException("CSV file path cannot be null or empty");
    }
}""",
        fix=r"""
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
}""",
    ),
    dict(
        id="CSV-19", sev="Minor", file="CSVValidator.java", lines="27-31", method="validateHeaders",
        title="Blank and duplicate headers are accepted",
        issue="Only null or empty arrays are rejected.",
        why="With duplicate headers, " + c("CSVRecord.toMap()") + " keeps one value and silently drops "
            "the other column.",
        current=r"""
if (headers == null || headers.length == 0) {
    throw new CSVException("Headers cannot be null or empty");
}""",
        fix=r"""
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
// For reads, CsvFormats.read(...) sets DuplicateHeaderMode.DISALLOW (Appendix A)""",
    ),
    dict(
        id="CSV-20", sev="Minor", file="CSVException.java", lines="3-6", method="constructors",
        title="No error code for callers to branch on",
        issue="Callers can only inspect the message text.",
        why="Steps that expect a failure, such as 'column not found', would have to match strings. An "
            "enum code is stable. The CSV conversion feature reuses the same codes.",
        current=r"""
public class CSVException extends RuntimeException {
    public CSVException(String message) { super(message); }
    public CSVException(String message, Throwable cause) { super(message, cause); }
}""",
        fix=r"""
public class CSVException extends RuntimeException {
    private final ErrorCode code;

    public CSVException(String message) { this(ErrorCode.GENERAL, message); }
    public CSVException(String message, Throwable cause) { this(ErrorCode.GENERAL, message, cause); }
    public CSVException(ErrorCode code, String message) { super(message); this.code = code; }
    public CSVException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
    public ErrorCode getCode() { return code; }
}""",
    ),
    dict(
        id="CSV-21", sev="Minor", file="CSVManager.java, CSVUtils.java",
        lines="Mgr 122, 170, 226; Utils 26, 56", method="format builders",
        title="Deprecated Builder.build()",
        issue="The IDE underlines " + c(".build()") + ". It is deprecated from commons-csv 1.12.",
        why="This removes the compiler warnings, part of the 12 shown in the IDE, and avoids a break on a "
            "future upgrade.",
        current=r""".build()""",
        fix=r""".get()     // requires commons-csv 1.12 or later; pin 1.14.x in the pom""",
    ),

    # ------------------------------------------------------------------ Nits
    dict(
        id="CSV-22", sev="Nit", file="CSVManager.java", lines="all public methods", method="all",
        title="Add Path overloads",
        issue="Only " + c("String filePath") + " is accepted.",
        why="Most RAFT code already holds a " + c("Path") + ". Converting it back to a String loses nothing "
            "but adds noise.",
        current=r"""public Map<String, String> readRow(String filePath, int rowNumber)""",
        fix=r"""
public Map<String, String> readRow(Path file, int rowNumber) { ... }
public Map<String, String> readRow(String filePath, int rowNumber) {
    return readRow(Paths.get(filePath), rowNumber);
}""",
    ),
    dict(
        id="CSV-23", sev="Nit", file="CSVUtils.java", lines="34, 49, 59", method="helpers",
        title="Internal helpers are public API",
        issue=c("replaceOriginalFile") + ", " + c("createPrinter") + " and " + c("deleteTempFile") +
              " are public.",
        why="Anything public in RAFT Core becomes a contract that consuming teams start to use.",
        current=r"""public static void deleteTempFile(Path tempFile) {""",
        fix=r"""static void deleteTempFile(Path tempFile) {     // package-private""",
    ),
]

# =====================================================================================
# 1. Summary
# =====================================================================================
doc.h1("1. Overall comment")
doc.p("Good start. Validation is separated out, try-with-resources is used throughout, and update/delete "
      "already go through a temp file. Before merge there are two blockers. " + c("updateCell") +
      " silently does nothing for an unknown column. The fixed temp-file name also breaks parallel runs. "
      "The major items are about memory use, safe writes, hardcoded format settings, the missing tests, "
      "and a commons-io version clash that breaks parsing at runtime. "
      "The suggested fixes add three small shared classes. They are " + c("CsvSettings") + ", " +
      c("CsvFormats") + " and " + c("SafeFileWriter") + ", shown in Appendix A. The CSV conversion "
      "feature reuses the same classes.")
doc.note("All suggested code in this document was compiled with Java 17 and run against commons-csv 1.14.1 "
         "and commons-io 2.20.0. The checks covered a BOM file, append without a trailing newline, update "
         "and delete with no temp files left, unknown column and out-of-bounds errors, and overwrite "
         "refusal.")
doc.note("Line numbers are taken from the PR branch as shown in the IDE screenshots of 03 Nov 2026. "
         "'Current code' is copied from those screenshots. 'Suggested change' is the proposed replacement. "
         "Appendix B gives the full refactored CSVManager, so the individual fixes do not have to be merged "
         "by hand.")

counts = {}
for cm in COMMENTS:
    counts[cm["sev"]] = counts.get(cm["sev"], 0) + 1
doc.table([["Severity", "Count", "Meaning"],
           ["Blocker", str(counts.get("Blocker", 0)), "Must be fixed before merge. Causes wrong results or data loss."],
           ["Major", str(counts.get("Major", 0)), "Should be fixed in this PR. Correctness, safety or design gap."],
           ["Minor", str(counts.get("Minor", 0)), "Fix in this PR if cheap, otherwise in a follow-up."],
           ["Nit", str(counts.get("Nit", 0)), "Optional clean-up."]],
          [60, 45, 405], colour_col=0)

doc.h2("Index of comments")
doc.table([["ID", "Severity", "File", "Lines", "Title"]] +
          [[cm["id"], cm["sev"], cm["file"], cm["lines"], cm["title"]] for cm in COMMENTS],
          [44, 50, 120, 96, 200], colour_col=1)

# =====================================================================================
# 2. Comments
# =====================================================================================
doc.page_break()
doc.h1("2. Review comments")


def meta_table(cm):
    sev_colour = SEVERITY_COLOURS[cm["sev"]]
    row_head = ["ID", "Severity", "File", "Lines", "Method"]
    row = [cm["id"], cm["sev"], cm["file"], cm["lines"], cm["method"]]
    data = [[Paragraph(h, CELL_HEAD) for h in row_head],
            [Paragraph(v, CELL_HEAD if i == 1 else CELL) for i, v in enumerate(row)]]
    t = Table(data, colWidths=[46, 50, 130, 120, 164])
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), NAVY),
        ("BACKGROUND", (1, 1), (1, 1), sev_colour),
        ("GRID", (0, 0), (-1, -1), 0.5, colors.HexColor("#CCCCCC")),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("TOPPADDING", (0, 0), (-1, -1), 3),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3),
    ]))
    return t


for cm in COMMENTS:
    head = [
        Paragraph(f"{cm['id']} &nbsp; {cm['title']}", H2),
        meta_table(cm),
        Paragraph("<b>Issue.</b> " + cm["issue"], BODY),
        Paragraph("<b>Reason.</b> " + cm["why"], BODY),
        Paragraph("<b>Current code</b>", BODY),
        Preformatted(cm["current"].strip("\n"), CODE),
    ]
    doc.keep(head)
    doc.p("<b>Suggested change</b>")
    doc.code(cm["fix"])
    doc.rule()

# =====================================================================================
# Appendix A - shared helpers
# =====================================================================================
doc.page_break()
doc.h1("Appendix A. Shared helper classes")
doc.p("These classes remove the duplication behind CSV-02, CSV-06, CSV-09, CSV-10 and CSV-16. They live in "
      + c("com.smbc.raft.core.csv") + ". The CSV conversion feature uses them as well, so the format and "
      "safe-write logic exists in exactly one place.")

doc.filepath("ErrorCode.java")
doc.code(r"""
package com.smbc.raft.core.csv;

public enum ErrorCode {
    GENERAL, INVALID_INPUT, FILE_NOT_FOUND, FILE_EXISTS, READ_ERROR, WRITE_ERROR,
    COLUMN_NOT_FOUND, ROW_OUT_OF_BOUNDS, ROW_WIDTH_MISMATCH,
    // used by the CSV conversion feature
    PARSE_ERROR, RECORD_PATH_NOT_FOUND, UNSUPPORTED_SHAPE, UNSUPPORTED_VALUE,
    MISSING_FIELD, UNSAFE_VALUE, ROW_COUNT_MISMATCH
}
""")

doc.filepath("CsvSettings.java")
doc.code(r"""
package com.smbc.raft.core.csv;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.nio.charset.Charset;

/** All CSV format settings in one immutable object. Loadable from JSON via Jackson. */
@Value
@Builder(toBuilder = true)
@Jacksonized
public class CsvSettings {

    public static final CsvSettings DEFAULT = CsvSettings.builder().build();

    public enum LineEnding {
        CRLF("\r\n"), LF("\n");
        private final String value;
        LineEnding(String value) { this.value = value; }
        public String value() { return value; }
    }

    @Builder.Default char delimiter = ',';
    @Builder.Default char quote = '"';
    @Builder.Default LineEnding lineEnding = LineEnding.CRLF;   // RFC 4180 default
    @Builder.Default String encoding = "UTF-8";
    @Builder.Default String nullValue = "";
    @Builder.Default boolean writeBom = false;                  // true = Excel-friendly UTF-8

    public Charset charset() {
        return Charset.forName(encoding);
    }
}
""")

doc.filepath("CsvFormats.java")
doc.code(r"""
package com.smbc.raft.core.csv;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.util.List;

/** The only place a CSVFormat is built. */
public final class CsvFormats {

    private CsvFormats() { }

    public static CSVFormat read(CsvSettings s) {
        return base(s)
                .setHeader()
                .setSkipHeaderRecord(true)
                .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
                .get();
    }

    /** headers == null means "do not print a header line" (append, converter). */
    public static CSVFormat write(CsvSettings s, List<String> headers) {
        CSVFormat.Builder builder = base(s);
        if (headers != null) {
            builder.setHeader(headers.toArray(String[]::new));
        }
        return builder.get();
    }

    private static CSVFormat.Builder base(CsvSettings s) {
        return CSVFormat.DEFAULT.builder()
                .setDelimiter(s.getDelimiter())
                .setQuote(s.getQuote())
                .setRecordSeparator(s.getLineEnding().value());
    }
}
""")

doc.filepath("SafeFileWriter.java")
doc.code(r"""
package com.smbc.raft.core.csv;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Writes to a unique temp file in the target folder, then moves it into place atomically. */
public final class SafeFileWriter {

    private static final Logger LOG = LoggerFactory.getLogger(SafeFileWriter.class);

    @FunctionalInterface
    public interface WriteAction<T> {
        T write(Writer writer) throws IOException;
    }

    private SafeFileWriter() { }

    public static <T> T write(Path target, boolean overwrite, CsvSettings settings,
                              WriteAction<T> action) {
        Path file = target.toAbsolutePath().normalize();
        if (!overwrite && Files.exists(file)) {
            throw new CSVException(ErrorCode.FILE_EXISTS,
                    "Target already exists and overwrite=false: " + file);
        }
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            temp = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
            T result;
            try (Writer writer = Files.newBufferedWriter(temp, settings.charset())) {
                if (settings.isWriteBom()) {
                    writer.write('\uFEFF');
                }
                result = action.write(writer);
            }
            move(temp, file);
            return result;
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write " + file, e);
        } finally {
            deleteQuietly(temp);     // no-op after a successful move
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path temp) {
        if (temp == null) {
            return;
        }
        try {
            Files.deleteIfExists(temp);
        } catch (IOException e) {
            LOG.warn("Could not delete temp file {}", temp, e);
        }
    }
}
""")
doc.note("On Linux agents, " + c("Files.createTempFile") + " creates the file with owner-only permissions, "
         "and the final file keeps them. If other users on the agent must read the output, set the "
         "permissions after the move.")

doc.filepath("CSVUtils.java (revised)")
doc.code(r"""
package com.smbc.raft.core.csv;

import org.apache.commons.csv.CSVParser;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.BOMInputStream;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class CSVUtils {

    private CSVUtils() { }

    public static CSVParser loadParser(Path csvPath, CsvSettings settings) {
        Reader reader = null;
        try {
            reader = new InputStreamReader(
                    BOMInputStream.builder().setPath(csvPath).get(), settings.charset());
            return CsvFormats.read(settings).parse(reader);
        } catch (IOException e) {
            IOUtils.closeQuietly(reader);
            throw new CSVException(ErrorCode.READ_ERROR, "Unable to read CSV file: " + csvPath, e);
        }
    }

    static int requireColumn(CSVParser parser, String column, Path file) {
        Integer index = parser.getHeaderMap().get(column);
        if (index == null) {
            throw new CSVException(ErrorCode.COLUMN_NOT_FOUND, "Column '" + column
                    + "' not found in " + file + ". Available: " + parser.getHeaderNames());
        }
        return index;
    }

    static List<String> readHeaders(Path file, CsvSettings settings) {
        try (CSVParser parser = loadParser(file, settings)) {
            List<String> headers = parser.getHeaderNames();
            if (headers.isEmpty()) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "CSV file has no header: " + file);
            }
            return headers;
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Unable to read header of " + file, e);
        }
    }

    static boolean endsWithNewLine(Path file) throws IOException {
        try (SeekableByteChannel channel = Files.newByteChannel(file)) {
            if (channel.size() == 0) {
                return true;
            }
            channel.position(channel.size() - 1);
            ByteBuffer last = ByteBuffer.allocate(1);
            channel.read(last);
            return last.get(0) == '\n';
        }
    }
}
""")
doc.filepath("CSVValidator.java (revised: CSV-07, CSV-18, CSV-19)")
doc.code(r"""
package com.smbc.raft.core.csv;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CSVValidator {

    private CSVValidator() { }

    public static void validateFilePath(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "CSV file path cannot be null or empty");
        }
    }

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

    public static void validateRows(List<List<String>> rows, int headerCount) {
        if (rows == null) {
            throw new CSVException(ErrorCode.INVALID_INPUT, "Rows cannot be null");
        }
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
""")

doc.note(c("replaceOriginalFile") + ", " + c("createPrinter") + " and " + c("deleteTempFile") +
         " are no longer needed because " + c("SafeFileWriter") + " and " + c("CsvFormats") +
         " cover them.")

# =====================================================================================
# Appendix B - refactored CSVManager
# =====================================================================================
doc.page_break()
doc.h1("Appendix B. Refactored CSVManager")
doc.p("This version applies CSV-01 to CSV-15 together. The public method names stay the same. Two "
      "behaviour changes are intentional and need a line in the PR description. First, " + c("writeCsv") +
      " no longer overwrites an existing file unless " + c("overwrite=true") + " is passed. Second, " +
      c("appendRow") + " requires the file to exist. Both methods currently show 'no usages', so no "
      "caller breaks.")
doc.filepath("src/main/java/com/smbc/raft/core/csv/CSVManager.java")
doc.code(r"""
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
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Row numbers are 0-based and exclude the header (0 = first data row = Excel row 2). */
public class CSVManager {

    private final CsvSettings settings;

    public CSVManager() {
        this(CsvSettings.DEFAULT);
    }

    public CSVManager(CsvSettings settings) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
    }

    // ------------------------------------------------------------------ read

    public String readCell(String filePath, int rowNumber, String columnName) {
        CSVValidator.validateColumnName(columnName);
        CSVValidator.validateRowNumber(rowNumber);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            CSVUtils.requireColumn(parser, columnName, file);
            return findRecord(parser, rowNumber, file).get(columnName);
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
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            List<Map<String, String>> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                rows.add(record.toMap());
            }
            return rows;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    public List<Map<String, String>> findRowsByColumnValue(String filePath, String columnName,
                                                           String value) {
        CSVValidator.validateColumnName(columnName);
        Path file = CSVValidator.validateReadableFile(filePath);
        try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
            CSVUtils.requireColumn(parser, columnName, file);
            List<Map<String, String>> results = new ArrayList<>();
            for (CSVRecord record : parser) {
                if (Objects.equals(value, record.get(columnName))) {
                    results.add(record.toMap());
                }
            }
            return results;
        } catch (IOException e) {
            throw readError(file, e);
        }
    }

    // ------------------------------------------------------------------ write

    public void writeCsv(String filePath, String[] headers, List<List<String>> rows) {
        writeCsv(filePath, headers, rows, false);
    }

    public void writeCsv(String filePath, String[] headers, List<List<String>> rows,
                         boolean overwrite) {
        CSVValidator.validateFilePath(filePath);
        CSVValidator.validateHeaders(headers);
        CSVValidator.validateRows(rows, headers.length);
        SafeFileWriter.write(Paths.get(filePath), overwrite, settings, writer -> {
            CSVPrinter printer = new CSVPrinter(writer,
                    CsvFormats.write(settings, Arrays.asList(headers)));
            for (List<String> row : rows) {
                printer.printRecord(row);
            }
            printer.flush();
            return null;
        });
    }

    public void appendRow(String filePath, List<String> row) {
        Path file = CSVValidator.validateReadableFile(filePath);
        List<String> headers = CSVUtils.readHeaders(file, settings);
        CSVValidator.validateRow(row, headers.size(), 0);
        try {
            boolean newLineNeeded = !CSVUtils.endsWithNewLine(file);
            try (Writer writer = Files.newBufferedWriter(file, settings.charset(),
                    StandardOpenOption.APPEND)) {
                CSVPrinter printer = new CSVPrinter(writer, CsvFormats.write(settings, null));
                if (newLineNeeded) {
                    printer.println();
                }
                printer.printRecord(row);
                printer.flush();
            }
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to append row to " + file, e);
        }
    }

    public void updateCell(String filePath, int rowNumber, String columnName, String newValue) {
        CSVValidator.validateColumnName(columnName);
        CSVValidator.validateRowNumber(rowNumber);
        Path file = CSVValidator.validateReadableFile(filePath);
        rewrite(file, (parser, printer) -> {
            int column = CSVUtils.requireColumn(parser, columnName, file);
            int index = 0;
            for (CSVRecord record : parser) {
                List<String> row = new ArrayList<>(record.toList());
                if (index == rowNumber) {
                    if (column >= row.size()) {
                        throw new CSVException(ErrorCode.ROW_WIDTH_MISMATCH, "Row " + rowNumber
                                + " has no value for column '" + columnName + "' in " + file);
                    }
                    row.set(column, newValue);
                }
                printer.printRecord(row);
                index++;
            }
            requireRowFound(rowNumber, index, file);
        });
    }

    public void deleteRow(String filePath, int rowNumber) {
        CSVValidator.validateRowNumber(rowNumber);
        Path file = CSVValidator.validateReadableFile(filePath);
        rewrite(file, (parser, printer) -> {
            int index = 0;
            for (CSVRecord record : parser) {
                if (index != rowNumber) {
                    printer.printRecord(record.toList());
                }
                index++;
            }
            requireRowFound(rowNumber, index, file);
        });
    }

    // ------------------------------------------------------------------ internals

    @FunctionalInterface
    private interface RowRewriter {
        void apply(CSVParser parser, CSVPrinter printer) throws IOException;
    }

    /** Streams the file into a temp copy; the original is replaced only if everything succeeds. */
    private void rewrite(Path file, RowRewriter rewriter) {
        SafeFileWriter.write(file, true, settings, writer -> {
            try (CSVParser parser = CSVUtils.loadParser(file, settings)) {
                CSVPrinter printer = new CSVPrinter(writer,
                        CsvFormats.write(settings, parser.getHeaderNames()));
                rewriter.apply(parser, printer);
                printer.flush();
            }
            return null;
        });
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

    private static void requireRowFound(int rowNumber, int rowCount, Path file) {
        if (rowNumber >= rowCount) {
            throw outOfBounds(rowNumber, rowCount, file);
        }
    }

    private static CSVException outOfBounds(int rowNumber, int rowCount, Path file) {
        return new CSVException(ErrorCode.ROW_OUT_OF_BOUNDS,
                "Row " + rowNumber + " out of bounds (data rows = " + rowCount + ") in " + file);
    }

    private static CSVException readError(Path file, IOException e) {
        return new CSVException(ErrorCode.READ_ERROR, "Failed to read CSV file " + file, e);
    }
}
""")

# =====================================================================================
# Appendix C - tests
# =====================================================================================
doc.h1("Appendix C. Minimum unit tests (CSV-12)")
doc.table([
    ["Area", "Test case", "Expected"],
    ["readCell", "Valid row and column", "Value returned"],
    ["readCell", "Unknown column", "CSVException with code COLUMN_NOT_FOUND"],
    ["readCell", "Row equal to row count", "ROW_OUT_OF_BOUNDS, message shows the row count"],
    ["readCell", "File saved by Excel with a BOM", "First column found by its plain name"],
    ["readCsv", "Quoted value containing comma and newline", "Single cell, value unchanged"],
    ["readCsv", "Missing file", "FILE_NOT_FOUND with absolute path"],
    ["findRows", "Header-only file and unknown column", "COLUMN_NOT_FOUND, not an empty list"],
    ["findRows", "value = null", "No exception, matches nothing"],
    ["writeCsv", "Target exists and overwrite=false", "FILE_EXISTS, original unchanged"],
    ["writeCsv", "Row with wrong width", "ROW_WIDTH_MISMATCH, no file created"],
    ["writeCsv", "Parent folder missing", "Folder created, file written"],
    ["appendRow", "File without trailing newline", "New row on its own line"],
    ["appendRow", "Missing file", "FILE_NOT_FOUND"],
    ["updateCell", "Unknown column", "COLUMN_NOT_FOUND, file unchanged (compare bytes)"],
    ["updateCell", "Row out of bounds", "ROW_OUT_OF_BOUNDS, file unchanged, no .tmp left"],
    ["update/delete", "Two threads on two different files in one folder", "Both succeed, no clash"],
    ["deleteRow", "Delete first and last row", "Remaining rows in the original order"],
    ["settings", "Pipe delimiter and LF line ending", "Read and write use the settings"],
], [70, 230, 210])

doc.build()
