package com.smbc.raft.core.csv;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class CSVManagerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final CSVManager csv = new CSVManager();

    private static final String TRADES = "TradeId,Ccy\r\nT1,USD\r\nT2,EUR\r\n";

    private Path file(String name, String content) throws Exception {
        Path path = path(name);
        Files.writeString(path, content);
        return path;
    }

    private Path path(String name) {
        return tmp.getRoot().toPath().resolve(name);
    }

    private long tempFiles() throws Exception {
        try (Stream<Path> files = Files.list(tmp.getRoot().toPath())) {
            return files.filter(p -> p.toString().endsWith(".tmp")).count();
        }
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    // ================================================================== fix 1: updateCell wrong column

    @Test
    public void updateCellWithWrongColumnFailsAndLeavesFileUnchanged() throws Exception {
        Path f = file("u.csv", TRADES);
        byte[] before = Files.readAllBytes(f);
        CSVException e = assertThrows(CSVException.class,
                () -> csv.updateCell(f.toString(), 0, "Currency", "GBP"));
        assertEquals("Column not found : Currency", e.getMessage());
        assertArrayEquals(before, Files.readAllBytes(f));
        assertEquals(0, tempFiles());
    }

    @Test
    public void updateCellStillUpdatesTheCell() throws Exception {
        String f = file("u.csv", TRADES).toString();
        csv.updateCell(f, 1, "Ccy", "JPY");
        assertEquals("JPY", csv.readCell(f, 1, "Ccy"));
        assertEquals("USD", csv.readCell(f, 0, "Ccy"));
    }

    // ================================================================== fix 2: unique temp file

    @Test
    public void tempFileNamesAreUniquePerCall() {
        Path original = path("same.csv");
        Path first = CSVUtils.createTempFile(original);
        Path second = CSVUtils.createTempFile(original);
        assertTrue(!first.equals(second));
        assertEquals(original.toAbsolutePath().getParent(), first.getParent());
        CSVUtils.deleteTempFile(first);
        CSVUtils.deleteTempFile(second);
    }

    @Test
    public void repeatedEditsOnOneFileKeepEveryChangeAndLeaveNoTempFiles() throws Exception {
        String f = file("same.csv", "Row,Value\r\n0,a\r\n1,b\r\n2,c\r\n").toString();
        for (int n = 0; n < 20; n++) {
            csv.updateCell(f, n % 3, "Value", "V" + n);
        }
        assertEquals("V18", csv.readCell(f, 0, "Value"));
        assertEquals("V19", csv.readCell(f, 1, "Value"));
        assertEquals("V17", csv.readCell(f, 2, "Value"));
        assertEquals(0, tempFiles());
    }

    // ================================================================== fix 3: null value

    @Test
    public void findRowsByColumnValueWithNullDoesNotThrow() throws Exception {
        assertTrue(csv.findRowsByColumnValue(file("t.csv", TRADES).toString(), "Ccy", null).isEmpty());
    }

    @Test
    public void findRowsByColumnValueFindsRowsAndRejectsWrongColumn() throws Exception {
        String f = file("t.csv", TRADES).toString();
        assertEquals("T2", csv.findRowsByColumnValue(f, "Ccy", "EUR").get(0).get("TradeId"));
        String headerOnly = file("h.csv", "TradeId,Ccy\r\n").toString();
        assertThrows(CSVException.class, () -> csv.findRowsByColumnValue(headerOnly, "Nope", "x"));
    }

    // ================================================================== fix 4: append newline

    @Test
    public void appendRowAfterFileWithoutTrailingNewLine() throws Exception {
        String f = file("a.csv", "TradeId,Ccy\r\nT1,USD").toString();
        csv.appendRow(f, List.of("T2", "GBP"));
        assertEquals("TradeId,Ccy\r\nT1,USD\r\nT2,GBP\r\n", Files.readString(path("a.csv")));
        assertEquals("GBP", csv.readCell(f, 1, "Ccy"));
    }

    @Test
    public void appendRowAfterNormalFile() throws Exception {
        String f = file("a.csv", TRADES).toString();
        csv.appendRow(f, List.of("T3", "GBP"));
        assertEquals(3, csv.readCsv(f).size());
    }

    // ================================================================== fix 5: one shared format

    @Test
    public void defaultFormatIsUnchanged() throws Exception {
        Path f = path("d.csv");
        csv.writeCsv(f.toString(), new String[]{"A", "B"}, List.of(List.of("1", "x,y")));
        assertEquals("A,B\r\n1,\"x,y\"\r\n", Files.readString(f));
    }

    @Test
    public void everyMethodWritesTheSameFormat() throws Exception {
        Path f = path("p.csv");
        csv.writeCsv(f.toString(), new String[]{"Id", "Note"}, List.of(List.of("1", "a,b")));
        csv.appendRow(f.toString(), List.of("2", "c"));
        csv.updateCell(f.toString(), 1, "Note", "d \"quoted\"");
        assertEquals("Id,Note\r\n1,\"a,b\"\r\n2,\"d \"\"quoted\"\"\"\r\n", Files.readString(f));
        assertEquals("a,b", csv.readCell(f.toString(), 0, "Note"));
        csv.deleteRow(f.toString(), 0);
        assertEquals("Id,Note\r\n2,\"d \"\"quoted\"\"\"\r\n", Files.readString(f));
    }

    // ================================================================== fix 6: Excel byte-order mark

    @Test
    public void excelByteOrderMarkDoesNotBreakFirstColumn() throws Exception {
        Path f = path("bom.csv");
        Files.write(f, new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        Files.writeString(f, TRADES, StandardOpenOption.APPEND);
        assertEquals("T1", csv.readCell(f.toString(), 0, "TradeId"));
        assertEquals("T2", csv.findRowsByColumnValue(f.toString(), "TradeId", "T2").get(0).get("TradeId"));
        csv.updateCell(f.toString(), 0, "TradeId", "T9");
        assertEquals("T9", csv.readCell(f.toString(), 0, "TradeId"));
    }

    // ================================================================== new: List of Maps

    @Test
    public void writeListOfMapsKeepsValuesExactly() throws Exception {
        Path f = path("maps.csv");
        csv.write(f.toString(), List.of(
                row("Id", "00123", "Amount", new BigDecimal("1500.50"), "Date", LocalDate.of(2026, 11, 3)),
                row("Id", "00456", "Amount", null, "Notional", 1.0E10)));
        assertEquals("Id,Amount,Date,Notional\r\n00123,1500.50,2026-11-03,\r\n00456,,,10000000000\r\n",
                Files.readString(f));
        assertEquals(2, csv.readCsv(f.toString()).size());
    }

    @Test
    public void writeListOfMapsWithHeaderOrder() throws Exception {
        Path f = path("order.csv");
        csv.write(f.toString(), List.of(row("Id", "T1", "Ccy", "USD", "Extra", 1)),
                "Ccy", "Id");
        assertEquals("Ccy,Id\r\nUSD,T1\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfMapsRejectsBadInput() {
        String f = path("bad.csv").toString();
        assertThrows(CSVException.class, () -> csv.write(f, (List<?>) null));
        assertThrows(CSVException.class, () -> csv.write(f, List.of()));        // no headers
        assertThrows(CSVException.class, () -> csv.write(f, List.of(row("P", new Object()))));
        assertTrue(Files.notExists(path("bad.csv")));
    }

    // ================================================================== new: List of Sets

    private static Set<Object> ordered(Object... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    @Test
    public void writeListOfSetsFirstSetIsHeader() throws Exception {
        Path f = path("sets.csv");
        csv.write(f.toString(), List.of(ordered("Id", "Ccy"), ordered("00123", "USD"),
                new TreeSet<>(List.of("A", "B"))));
        assertEquals("Id,Ccy\r\n00123,USD\r\nA,B\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfSetsWithSeparateHeaders() throws Exception {
        Path f = path("sets2.csv");
        csv.write(f.toString(), List.of(ordered("00123", "USD")), new String[]{"Id", "Ccy"});
        assertEquals("Id,Ccy\r\n00123,USD\r\n", Files.readString(f));
    }

    @Test
    public void writeListOfSetsRejectsHashSetAndCollapsedDuplicates() {
        String f = path("hash.csv").toString();
        CSVException unordered = assertThrows(CSVException.class, () -> csv.write(f,
                List.of(ordered("Id", "Ccy"), new HashSet<>(List.of("00123", "USD")))));
        assertTrue(unordered.getMessage().contains("no fixed order"));
        // "USD","USD" becomes one value in a Set, so the row is shorter than the header
        assertThrows(CSVException.class, () -> csv.write(f,
                List.of(ordered("Ccy1", "Ccy2"), ordered("USD", "USD"))));
        assertTrue(Files.notExists(path("hash.csv")));
    }

    // ================================================================== new: 2D array

    @Test
    public void write2DStringArrayFirstRowIsHeader() throws Exception {
        Path f = path("array.csv");
        csv.write(f.toString(), new String[][]{{"Id", "Ccy"}, {"00123", "USD"}, {"00456", "EUR"}});
        assertEquals("Id,Ccy\r\n00123,USD\r\n00456,EUR\r\n", Files.readString(f));
    }

    @Test
    public void write2DObjectArrayWithHeaders() throws Exception {
        Path f = path("objects.csv");
        csv.write(f.toString(), new Object[][]{{"00123", new BigDecimal("1.50"), true, null}},
                new String[]{"Id", "Price", "Active", "Note"});
        assertEquals("Id,Price,Active,Note\r\n00123,1.50,true,\r\n", Files.readString(f));
    }

    @Test
    public void write2DArrayErrors() {
        String f = path("err.csv").toString();
        assertThrows(CSVException.class, () -> csv.write(f, (Object[][]) null));
        assertThrows(CSVException.class, () -> csv.write(f, new String[][]{{"A", "B"}, {"1"}}));
        assertThrows(CSVException.class, () -> csv.write(f, new String[][]{{"1"}},
                new String[]{"A", "A"}));
        assertThrows(CSVException.class, () -> csv.write(f, new String[][]{{"A"}, null}));
        assertTrue(Files.notExists(path("err.csv")));
    }

    @Test
    public void writeCreatesMissingFolders() throws Exception {
        Path f = path("out/nested/new.csv");
        csv.write(f.toString(), new Object[][]{{"A", "B"}, {"1.5", null}});
        assertEquals("A,B\r\n1.5,\r\n", Files.readString(f));
    }

    @Test
    public void failedWriteLeavesExistingFileAndNoTempFile() throws Exception {
        Path f = file("keep.csv", TRADES);
        assertThrows(CSVException.class, () -> csv.write(f.toString(),
                new Object[][]{{"A"}, {new Object()}}));
        assertEquals(TRADES, Files.readString(f));
        assertEquals(0, tempFiles());
    }

    // ================================================================== new: one write method

    @Test
    public void writeListOfListsFirstListIsHeaderOrHeadersPassed() throws Exception {
        Path f = path("lists.csv");
        csv.write(f.toString(), List.of(List.of("Id", "Qty"), List.of("00123", 5)));
        assertEquals("Id,Qty\r\n00123,5\r\n", Files.readString(f));
        csv.write(f.toString(), List.of(List.of("00456", 7)), "Id", "Qty");
        assertEquals("Id,Qty\r\n00456,7\r\n", Files.readString(f));
    }

    @Test
    public void writeRejectsMixedOrPlainRows() {
        String f = path("mixed.csv").toString();
        CSVException mixed = assertThrows(CSVException.class, () -> csv.write(f,
                List.of(row("Id", "1"), ordered("2"))));
        assertEquals("Row 1 is a Set but earlier rows are Map", mixed.getMessage());
        CSVException plain = assertThrows(CSVException.class, () -> csv.write(f, List.of("a", "b")));
        assertEquals("Row 0 is a String; use Maps, Sets or Lists", plain.getMessage());
        assertThrows(CSVException.class, () -> csv.write(f, Arrays.asList(row("Id", "1"), null)));
        assertTrue(Files.notExists(path("mixed.csv")));
    }

    @Test
    public void writeEmptyListWithHeadersGivesHeaderOnlyFile() throws Exception {
        Path f = path("empty.csv");
        csv.write(f.toString(), List.of(), "Id", "Ccy");
        assertEquals("Id,Ccy\r\n", Files.readString(f));
    }

    // ================================================================== original behaviour

    @Test
    public void originalReadMethods() throws Exception {
        String f = file("t.csv", TRADES).toString();
        assertEquals("EUR", csv.readCell(f, 1, "Ccy"));
        assertEquals("T1", csv.readRow(f, 0).get("TradeId"));
        assertEquals(2, csv.readCsv(f).size());
        assertThrows(CSVException.class, () -> csv.readCell(f, 2, "Ccy"));
        assertThrows(CSVException.class, () -> csv.readCell(f, 0, "Nope"));
    }

    @Test
    public void writeCsvStillOverwritesAndDeleteRowStillWorks() throws Exception {
        Path f = file("w.csv", "old\r\n");
        csv.writeCsv(f.toString(), new String[]{"Id"}, List.of(List.of("1"), List.of("2"), List.of("3")));
        csv.deleteRow(f.toString(), 1);
        assertEquals("Id\r\n1\r\n3\r\n", Files.readString(f));
        assertThrows(CSVException.class, () -> csv.deleteRow(f.toString(), 5));
    }

    @Test
    public void toTextHelper() {
        assertEquals("00123", CSVUtils.toText("00123"));
        assertEquals("1500.50", CSVUtils.toText(new BigDecimal("1500.50")));
        assertEquals("10000000000", CSVUtils.toText(1.0E10));
        assertEquals("0.1", CSVUtils.toText(0.1));
        assertEquals("2026-11-03", CSVUtils.toText(LocalDate.of(2026, 11, 3)));
        assertEquals("", CSVUtils.toText(null));
        assertThrows(CSVException.class, () -> CSVUtils.toText(List.of(1)));
    }
}
