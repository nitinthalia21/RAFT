package com.smbc.raft.core.csv;

import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.export.ExportResult;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class CSVManagerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final CSVManager csv = new CSVManager();

    private Path file(String name, String content) throws Exception {
        Path path = tmp.getRoot().toPath().resolve(name);
        Files.writeString(path, content);
        return path;
    }

    private static ErrorCode codeOf(Runnable action) {
        try {
            action.run();
        } catch (CSVException e) {
            return e.getCode();
        }
        fail("expected CSVException");
        return null;
    }

    private static final String TRADES = "TradeId,Ccy\r\nT1,USD\r\nT2,EUR\r\n";

    // ------------------------------------------------------------------ original methods

    @Test
    public void readCellReturnsValue() throws Exception {
        assertEquals("EUR", csv.readCell(file("t.csv", TRADES).toString(), 1, "Ccy"));
    }

    @Test
    public void readCellUnknownColumn() throws Exception {
        String f = file("t.csv", TRADES).toString();
        assertEquals(ErrorCode.COLUMN_NOT_FOUND, codeOf(() -> csv.readCell(f, 0, "Nope")));
    }

    @Test
    public void readCellRowOutOfBoundsShowsRowCount() throws Exception {
        String f = file("t.csv", TRADES).toString();
        try {
            csv.readCell(f, 2, "Ccy");
            fail();
        } catch (CSVException e) {
            assertEquals(ErrorCode.ROW_OUT_OF_BOUNDS, e.getCode());
            assertTrue(e.getMessage().contains("data rows = 2"));
        }
    }

    @Test
    public void excelByteOrderMarkIsSkipped() throws Exception {
        Path f = tmp.getRoot().toPath().resolve("bom.csv");
        Files.write(f, new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        Files.writeString(f, TRADES, java.nio.file.StandardOpenOption.APPEND);
        assertEquals("T1", csv.readCell(f.toString(), 0, "TradeId"));
    }

    @Test
    public void quotedCommaAndNewLineStayInOneCell() throws Exception {
        String f = file("q.csv", "Id,Note\r\n1,\"a,b\r\nc\"\r\n").toString();
        assertEquals("a,b\r\nc", csv.readCell(f, 0, "Note"));
    }

    @Test
    public void missingFileIsReportedClearly() {
        String f = tmp.getRoot().toPath().resolve("none.csv").toString();
        assertEquals(ErrorCode.FILE_NOT_FOUND, codeOf(() -> csv.readCsv(f)));
    }

    @Test
    public void findRowsUnknownColumnOnHeaderOnlyFile() throws Exception {
        String f = file("h.csv", "TradeId,Ccy\r\n").toString();
        assertEquals(ErrorCode.COLUMN_NOT_FOUND,
                codeOf(() -> csv.findRowsByColumnValue(f, "Nope", "x")));
    }

    @Test
    public void findRowsWithNullValueDoesNotThrow() throws Exception {
        assertTrue(csv.findRowsByColumnValue(file("t.csv", TRADES).toString(), "Ccy", null).isEmpty());
    }

    @Test
    public void writeCsvOriginalSignatureStillOverwrites() throws Exception {
        Path f = file("w.csv", "old\r\n");
        csv.writeCsv(f.toString(), new String[]{"A"}, List.of(List.of("1")));
        assertEquals("A\r\n1\r\n", Files.readString(f));
    }

    @Test
    public void writeCsvCanRefuseToOverwrite() throws Exception {
        Path f = file("w.csv", "old\r\n");
        assertEquals(ErrorCode.FILE_EXISTS, codeOf(() ->
                csv.writeCsv(f.toString(), new String[]{"A"}, List.of(List.of("1")), false)));
        assertEquals("old\r\n", Files.readString(f));
    }

    @Test
    public void writeCsvRejectsRaggedRowAndWritesNothing() {
        Path f = tmp.getRoot().toPath().resolve("r.csv");
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, codeOf(() ->
                csv.writeCsv(f.toString(), new String[]{"A", "B"}, List.of(List.of("1")))));
        assertTrue(Files.notExists(f));
    }

    @Test
    public void writeCsvCreatesParentFolders() throws Exception {
        Path f = tmp.getRoot().toPath().resolve("a/b/c.csv");
        csv.writeCsv(f.toString(), new String[]{"A"}, List.of(List.of("1")));
        assertTrue(Files.exists(f));
    }

    @Test
    public void appendRowAfterFileWithoutTrailingNewLine() throws Exception {
        String f = file("a.csv", "TradeId,Ccy\r\nT1,USD").toString();
        csv.appendRow(f, List.of("T2", "GBP"));
        assertEquals("GBP", csv.readCell(f, 1, "Ccy"));
        assertEquals(2, csv.countRows(f));
    }

    @Test
    public void appendRowToMissingFile() {
        String f = tmp.getRoot().toPath().resolve("none.csv").toString();
        assertEquals(ErrorCode.FILE_NOT_FOUND, codeOf(() -> csv.appendRow(f, List.of("x"))));
    }

    @Test
    public void updateCellUnknownColumnLeavesFileUnchanged() throws Exception {
        Path f = file("u.csv", TRADES);
        byte[] before = Files.readAllBytes(f);
        assertEquals(ErrorCode.COLUMN_NOT_FOUND, codeOf(() -> csv.updateCell(f.toString(), 0, "Nope", "x")));
        assertArrayEquals(before, Files.readAllBytes(f));
    }

    @Test
    public void updateCellOutOfBoundsLeavesFileUnchangedAndNoTempFile() throws Exception {
        Path f = file("u.csv", "TradeId,Ccy\nT1,USD\n");             // LF, would change if rewritten
        byte[] before = Files.readAllBytes(f);
        assertEquals(ErrorCode.ROW_OUT_OF_BOUNDS, codeOf(() -> csv.updateCell(f.toString(), 5, "Ccy", "x")));
        assertArrayEquals(before, Files.readAllBytes(f));
        try (var files = Files.list(tmp.getRoot().toPath())) {
            assertEquals(0, files.filter(p -> p.toString().endsWith(".tmp")).count());
        }
    }

    @Test
    public void updateCellChangesOneCell() throws Exception {
        String f = file("u.csv", TRADES).toString();
        csv.updateCell(f, 1, "Ccy", "JPY");
        assertEquals(List.of("USD", "JPY"), csv.readColumn(f, "Ccy"));
    }

    @Test
    public void deleteRowKeepsOrder() throws Exception {
        String f = file("d.csv", "Id\r\n1\r\n2\r\n3\r\n").toString();
        csv.deleteRow(f, 0);
        csv.deleteRow(f, 1);
        assertEquals(List.of("2"), csv.readColumn(f, "Id"));
    }

    @Test
    public void parallelUpdatesOnDifferentFilesInOneFolder() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> jobs = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String f = file("p" + i + ".csv", TRADES).toString();
                jobs.add(pool.submit(() -> {
                    for (int n = 0; n < 20; n++) {
                        csv.updateCell(f, 0, "Ccy", "V" + n);
                    }
                }));
            }
            for (Future<?> job : jobs) {
                job.get();
            }
            for (int i = 0; i < 8; i++) {
                assertEquals("V19", csv.readCell(tmp.getRoot().toPath().resolve("p" + i + ".csv")
                        .toString(), 0, "Ccy"));
            }
        } finally {
            pool.shutdown();
        }
    }

    @Test
    public void duplicateHeadersAreRejectedOnRead() throws Exception {
        String f = file("dup.csv", "A,A\r\n1,2\r\n").toString();
        assertEquals(ErrorCode.READ_ERROR, codeOf(() -> csv.readCsv(f)));
    }

    // ------------------------------------------------------------------ settings

    @Test
    public void pipeDelimitedWithLineFeed() throws Exception {
        CSVManager pipe = new CSVManager(CsvSettings.builder().delimiter('|')
                .lineEnding(CsvSettings.LineEnding.LF).build());
        Path f = tmp.getRoot().toPath().resolve("p.csv");
        pipe.writeCsv(f.toString(), new String[]{"A", "B"}, List.of(List.of("1", "x,y")));
        assertEquals("A|B\n1|x,y\n", Files.readString(f));
        assertEquals("x,y", pipe.readCell(f.toString(), 0, "B"));
    }

    @Test
    public void headerCaseTrimAndComments() throws Exception {
        CSVManager relaxed = new CSVManager(CsvSettings.builder().ignoreHeaderCase(true)
                .trimValues(true).commentMarker('#').build());
        String f = file("r.csv", "# exported 03/11\r\nTradeId , Ccy\r\n T1 , USD \r\n").toString();
        assertEquals("USD", relaxed.readCell(f, 0, "ccy"));
    }

    @Test
    public void windows1252Encoding() throws Exception {
        Path f = tmp.getRoot().toPath().resolve("w.csv");
        Files.write(f, "Name\r\nCafé\r\n".getBytes("windows-1252"));
        CSVManager cp1252 = new CSVManager(CsvSettings.builder().encoding("windows-1252").build());
        assertEquals("Café", cp1252.readCell(f.toString(), 0, "Name"));
    }

    // ------------------------------------------------------------------ new methods

    @Test
    public void headersColumnAndCount() throws Exception {
        String f = file("t.csv", TRADES).toString();
        assertEquals(List.of("TradeId", "Ccy"), csv.getHeaders(f));
        assertEquals(List.of("T1", "T2"), csv.readColumn(f, "TradeId"));
        assertEquals(2, csv.countRows(f));
    }

    @Test
    public void findRowsWithAnyCondition() throws Exception {
        String f = file("f.csv", "Id,Ccy,Amt\r\n1,USD,10\r\n2,USD,99\r\n3,EUR,99\r\n").toString();
        List<Map<String, String>> rows = csv.findRows(f,
                r -> "USD".equals(r.get("Ccy")) && Integer.parseInt(r.get("Amt")) > 50);
        assertEquals(1, rows.size());
        assertEquals("2", rows.get(0).get("Id"));
    }

    @Test
    public void appendSeveralRows() throws Exception {
        String f = file("a.csv", TRADES).toString();
        csv.appendRows(f, List.of(List.of("T3", "GBP"), List.of("T4", "JPY")));
        assertEquals(4, csv.countRows(f));
    }

    @Test
    public void updateAndDeleteMatchingRows() throws Exception {
        String f = file("m.csv", "Id,Ccy\r\n1,USD\r\n2,USD\r\n3,EUR\r\n").toString();
        assertEquals(2, csv.updateCells(f, r -> "USD".equals(r.get("Ccy")), "Ccy", "GBP"));
        assertEquals(List.of("GBP", "GBP", "EUR"), csv.readColumn(f, "Ccy"));
        assertEquals(1, csv.deleteRows(f, r -> "EUR".equals(r.get("Ccy"))));
        assertEquals(2, csv.countRows(f));
    }

    @Test
    public void updateWithNoMatchLeavesFileBytesUnchanged() throws Exception {
        Path f = file("n.csv", "Id,Ccy\n1,USD\n");
        byte[] before = Files.readAllBytes(f);
        assertEquals(0, csv.updateCells(f.toString(), r -> false, "Ccy", "x"));
        assertArrayEquals(before, Files.readAllBytes(f));
    }

    @Test
    public void readColumnReturnsNullForShortRow() throws Exception {
        String f = file("s.csv", "A,B\r\n1,2\r\n3\r\n").toString();
        assertNull(csv.readColumn(f, "B").get(1));
    }

    // ------------------------------------------------------------------ write List of Maps

    private Path out(String name) {
        return tmp.getRoot().toPath().resolve(name);
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    @Test
    public void writeListOfMapsKeepsValuesExactly() throws Exception {
        Path f = out("maps.csv");
        ExportResult r = csv.writeListOfMaps(f.toString(), List.of(
                row("Id", "00123", "Amount", new BigDecimal("1500.50"), "Date", LocalDate.of(2026, 11, 3)),
                row("Id", "00456", "Amount", null, "Note", "=cmd")));
        assertEquals("Id,Amount,Date,Note\r\n00123,1500.50,2026-11-03,\r\n00456,,,'=cmd\r\n",
                Files.readString(f));
        assertEquals("input=2, written=2, skipped=0", r.summary().replaceAll(", file=.*", ""));
        assertEquals(2, csv.countRows(f.toString()));
    }

    @Test
    public void writeListOfMapsWithColumnOrderAndNoOverwrite() throws Exception {
        Path f = out("cols.csv");
        csv.writeListOfMaps(f.toString(), List.of(row("Id", "T1", "Ccy", "USD", "Extra", 1)),
                List.of("Ccy", "Id"), false);
        assertEquals("Ccy,Id\r\nUSD,T1\r\n", Files.readString(f));
        assertEquals(ErrorCode.FILE_EXISTS, codeOf(() -> csv.writeListOfMaps(f.toString(),
                List.of(row("Id", "T2")), null, false)));
        assertEquals("Ccy,Id\r\nUSD,T1\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfMapsRejectsBadInput() {
        String f = out("bad.csv").toString();
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv.writeListOfMaps(f, null)));
        assertEquals(ErrorCode.UNSUPPORTED_VALUE, codeOf(() -> csv.writeListOfMaps(f,
                List.of(row("Pojo", new Object())))));
        assertTrue(Files.notExists(out("bad.csv")));
    }

    // ------------------------------------------------------------------ write List of Sets

    private static Set<Object> ordered(Object... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    @Test
    public void writeListOfSetsFirstSetIsHeader() throws Exception {
        Path f = out("sets.csv");
        csv.writeListOfSets(f.toString(), List.of(ordered("Id", "Ccy"), ordered("00123", "USD"),
                new TreeSet<>(List.of("A", "B"))));
        assertEquals("Id,Ccy\r\n00123,USD\r\nA,B\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfSetsWithSeparateHeaders() throws Exception {
        Path f = out("sets2.csv");
        csv.writeListOfSets(f.toString(), List.of(ordered("00123", "USD")), new String[]{"Id", "Ccy"}, true);
        assertEquals("Id,Ccy\r\n00123,USD\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfSetsRejectsUnorderedSetsAndLostDuplicates() {
        String f = out("hash.csv").toString();
        Set<Object> unordered = new HashSet<>(List.of("00123", "USD"));
        assertEquals(ErrorCode.UNSUPPORTED_SHAPE, codeOf(() -> csv.writeListOfSets(f,
                List.of(ordered("Id", "Ccy"), unordered))));
        // "USD","USD" collapses to one value in a Set, so the row is too short
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, codeOf(() -> csv.writeListOfSets(f,
                List.of(ordered("Ccy1", "Ccy2"), ordered("USD", "USD")))));
        assertTrue(Files.notExists(out("hash.csv")));
    }

    // ------------------------------------------------------------------ write 2D array

    @Test
    public void write2DArrayFirstRowIsHeader() throws Exception {
        Path f = out("array.csv");
        csv.write2DArray(f.toString(), new String[][]{{"Id", "Ccy"}, {"00123", "USD"}, {"00456", "EUR"}});
        assertEquals("Id,Ccy\r\n00123,USD\r\n00456,EUR\r\n", Files.readString(f));
    }

    @Test
    public void write2DObjectArrayWithHeaders() throws Exception {
        Path f = out("objects.csv");
        csv.write2DArray(f.toString(), new Object[][]{{"00123", new BigDecimal("1.50"), 1.0E10, null}},
                new String[]{"Id", "Price", "Notional", "Note"}, true);
        assertEquals("Id,Price,Notional,Note\r\n00123,1.50,10000000000,\r\n", Files.readString(f));
    }

    @Test
    public void write2DArrayErrors() {
        String f = out("err.csv").toString();
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv.write2DArray(f, null)));
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, codeOf(() -> csv.write2DArray(f,
                new String[][]{{"A", "B"}, {"1"}})));
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv.write2DArray(f,
                new String[][]{{"1"}}, new String[]{"A", "A"}, true)));
    }

    @Test
    public void writeMethodsUseTheManagerSettings() throws Exception {
        CSVManager pipe = new CSVManager(CsvSettings.builder().delimiter('|')
                .lineEnding(CsvSettings.LineEnding.LF).nullValue("NULL").build());
        Path f = out("pipe.csv");
        pipe.write2DArray(f.toString(), new Object[][]{{"A", "B"}, {"x,y", null}});
        assertEquals("A|B\nx,y|NULL\n", Files.readString(f));
        assertEquals("x,y", pipe.readCell(f.toString(), 0, "A"));
    }

    // ------------------------------------------------------------------ backward compatibility

    @Test
    public void originalHelperSignaturesStillWork() throws Exception {
        Path f = file("t.csv", TRADES);
        try (CSVParser parser = CSVUtils.loadParser(f)) {
            assertEquals(List.of("TradeId", "Ccy"), parser.getHeaderNames());
        }
        StringWriter out = new StringWriter();
        try (CSVPrinter printer = CSVUtils.createPrinter(out, Arrays.asList("A", "B"))) {
            printer.printRecord("1", "2");
        }
        assertEquals("A,B\r\n1,2\r\n", out.toString());
        CSVValidator.validateRows(List.of(List.of("any", "width")));
        assertEquals(ErrorCode.GENERAL, new CSVException("old style").getCode());
        assertEquals(StandardCharsets.UTF_8, CsvSettings.DEFAULT.charset());
    }
}
