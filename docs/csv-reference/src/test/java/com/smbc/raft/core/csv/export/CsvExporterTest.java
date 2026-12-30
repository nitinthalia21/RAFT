package com.smbc.raft.core.csv.export;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.CSVManager;
import com.smbc.raft.core.csv.CsvSettings;
import com.smbc.raft.core.csv.export.CsvExporter.Input;
import com.smbc.raft.core.csv.export.ExportOptions.ArrayMode;
import com.smbc.raft.core.csv.export.ExportOptions.ErrorMode;
import com.smbc.raft.core.csv.export.ExportOptions.ExcelNumbers;
import com.smbc.raft.core.csv.export.ExportOptions.InjectionMode;
import com.smbc.raft.core.csv.export.ExportOptions.MissingField;
import com.smbc.raft.core.csv.export.ExportOptions.Shape;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.OutputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class CsvExporterTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final CsvExporter exporter = new CsvExporter();

    /** LF line endings keep the expected strings readable. */
    private static final ExportOptions LF = ExportOptions.builder()
            .settings(CsvSettings.builder().lineEnding(CsvSettings.LineEnding.LF).build()).build();

    private String csv(Input input) {
        return exporter.toCsvString(input, LF);
    }

    private String csv(Input input, ExportOptions options) {
        return exporter.toCsvString(input, options);
    }

    private static ExportOptions.ExportOptionsBuilder opt() {
        return LF.toBuilder();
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

    private static Map<String, Object> m(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private Path file(String name, String content) throws Exception {
        Path path = tmp.getRoot().toPath().resolve(name);
        Files.writeString(path, content);
        return path;
    }

    // ================================================================== the eight shapes

    @Test
    public void listOfMaps() {
        assertEquals("id,amount,ccy\n00123,1500.50,USD\n00456,,EUR\n", csv(Input.of(List.of(
                m("id", "00123", "amount", new BigDecimal("1500.50"), "ccy", "USD"),
                m("id", "00456", "ccy", "EUR")))));
    }

    @Test
    public void listOfListsHeaderInFirstRow() {
        assertEquals("id,amount\n00123,10\n00456,-5.5\n", csv(Input.of(List.of(
                List.of("id", "amount"), List.of("00123", 10), List.of("00456", -5.5)))));
    }

    @Test
    public void listOfListsHeaderGivenSeparately() {
        assertEquals("id,amount\n00123,10\n", csv(Input.of(List.of(List.of("00123", 10))),
                opt().firstRowIsHeader(false).columns(List.of("id", "amount")).build()));
    }

    @Test
    public void mapOfLists() {
        assertEquals("id,ccy\n00123,USD\n00456,EUR\n", csv(Input.of(m(
                "id", List.of("00123", "00456"), "ccy", List.of("USD", "EUR")))));
    }

    @Test
    public void mapOfListsWithUnequalLengths() {
        assertEquals("id,ccy\n1,USD\n2,\n", csv(Input.of(m("id", List.of(1, 2), "ccy", List.of("USD")))));
    }

    @Test
    public void mapOfMapsWithIdColumn() {
        Map<String, Object> data = m("T1", m("ccy", "USD", "amount", 10), "T2", m("ccy", "EUR", "amount", 20));
        assertEquals("key,ccy,amount\nT1,USD,10\nT2,EUR,20\n", csv(Input.of(data)));
        assertEquals("tradeId,ccy,amount\nT1,USD,10\nT2,EUR,20\n",
                csv(Input.of(data), opt().keyColumn("tradeId").build()));
    }

    @Test
    public void simpleMapAsOneRow() {
        assertEquals("id,ccy,note\n00123,USD,\n", csv(Input.of(m("id", "00123", "ccy", "USD", "note", null))));
    }

    @Test
    public void simpleMapAsKeyValueColumns() {
        Map<String, Object> data = m("id", "00123", "ccy", "USD");
        assertEquals("key,value\nid,00123\nccy,USD\n", csv(Input.of(data), opt().shape(Shape.KEY_VALUE).build()));
        assertEquals("Field,Value\nid,00123\nccy,USD\n", csv(Input.of(data),
                opt().shape(Shape.KEY_VALUE).keyColumn("Field").valueColumn("Value").build()));
    }

    @Test
    public void simpleListAndSets() {
        assertEquals("value\n00123\n00456\n", csv(Input.of(List.of("00123", "00456"))));
        assertEquals("value\nb\na\n", csv(Input.of(new LinkedHashSet<>(List.of("b", "a")))));
        assertEquals("value\na\nb\n", csv(Input.of(new TreeSet<>(Set.of("b", "a")))));
        assertEquals("TradeId\nx\n", csv(Input.of(List.of("x")), opt().valueColumn("TradeId").build()));
    }

    @Test
    public void setOfMaps() {
        Set<Map<String, Object>> data = new LinkedHashSet<>();
        data.add(m("id", "00123", "ccy", "USD"));
        data.add(m("id", "00456", "ccy", "EUR"));
        assertEquals("id,ccy\n00123,USD\n00456,EUR\n", csv(Input.of(data)));
    }

    @Test
    public void twoDimensionalArrays() {
        String[][] strings = {{"id", "ccy"}, {"00123", "USD"}};
        assertEquals("id,ccy\n00123,USD\n", csv(Input.of(strings)));
        Object[][] objects = {{"id", "amount", "date"},
                {"00123", new BigDecimal("1.50"), LocalDate.of(2026, 11, 3)}, {"00456", null, null}};
        assertEquals("id,amount,date\n00123,1.50,2026-11-03\n00456,,\n", csv(Input.of(objects)));
        assertEquals("id,qty\n00123,1\n", csv(Input.of(new Object[][]{{"00123", 1}}),
                opt().firstRowIsHeader(false).columns(List.of("id", "qty")).build()));
    }

    // ================================================================== edge cases

    @Test
    public void emptyInput() {
        assertEquals("", csv(Input.of(List.of())));
        assertEquals("id,ccy\n", csv(Input.of(List.of()), opt().columns(List.of("id", "ccy")).build()));
    }

    @Test
    public void raggedRowsInSkipAndFailMode() {
        List<List<Object>> data = List.of(List.of("a", "b"), List.of(1, 2), List.of(3));
        ExportResult r = exporter.write(Input.of(data), new StringWriter(),
                opt().errorMode(ErrorMode.SKIP_AND_REPORT).build());
        assertEquals("input=2, written=1, skipped=1", r.summary());
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, r.skipped().get(0).code());
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, codeOf(() -> csv(Input.of(data))));
    }

    @Test
    public void badItemsAndClashes() {
        Set<Object> mixed = new LinkedHashSet<>(List.of(m("id", "1"), "not a map"));
        assertEquals(ErrorCode.UNSUPPORTED_SHAPE, codeOf(() -> csv(Input.of(mixed))));
        ExportResult r = exporter.write(Input.of(new String[][]{{"id"}, null, {"2"}}), new StringWriter(),
                opt().errorMode(ErrorMode.SKIP_AND_REPORT).build());
        assertEquals("input=2, written=1, skipped=1", r.summary());
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.of(m("T1", m("key", "x"))))));
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.of(List.of(List.of("id", "id"))))));
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.of((Object[][]) null))));
    }

    @Test
    public void pojoIsRejected() {
        assertEquals(ErrorCode.UNSUPPORTED_VALUE, codeOf(() -> csv(Input.of(List.of(m("p", new Object()))))));
    }

    @Test
    public void emptySingleColumnValueIsKeptAsQuotedEmpty() throws Exception {
        assertEquals("value\na\n\"\"\nc\n", csv(Input.of(Arrays.asList("a", null, "c"))));
        Path out = tmp.getRoot().toPath().resolve("n.csv");
        exporter.toFile(Input.of(Arrays.asList("a", null, "c")), out, LF);
        assertEquals(3, new CSVManager().countRows(out.toString()));
    }

    @Test
    public void escapingAndInjectionGuard() {
        assertEquals("value\n\"a,b\"\n\"say \"\"hi\"\"\"\n\"x\ny\"\n",
                csv(Input.of(List.of("a,b", "say \"hi\"", "x\ny"))));
        assertEquals("value\n'=SUM(A1)\n-20\n'@x\n+5\n", csv(Input.of(List.of("=SUM(A1)", "-20", "@x", "+5"))));
        assertEquals("value\n=SUM(A1)\n", csv(Input.of(List.of("=SUM(A1)")),
                opt().injectionMode(InjectionMode.OFF).build()));
        assertEquals(ErrorCode.UNSAFE_VALUE, codeOf(() -> csv(Input.of(List.of("=1+1")),
                opt().injectionMode(InjectionMode.REJECT).build())));
    }

    @Test
    public void numbersAndDatesAreNotChanged() {
        assertEquals("a,b,c,d\n10000000000,0.1,12345678901234567890,1.0\n", csv(Input.of(List.of(
                m("a", 1.0E10, "b", 0.1, "c", new BigInteger("12345678901234567890"), "d", 1.0)))));
        assertEquals("d\n03/11/2026\n", csv(Input.of(List.of(m("d", LocalDate.of(2026, 11, 3)))),
                opt().datePattern("dd/MM/yyyy").build()));
    }

    @Test
    public void missingFieldCanFail() {
        List<Map<String, Object>> data = List.of(m("a", 1, "b", 2), m("a", 3));
        assertEquals(ErrorCode.MISSING_FIELD, codeOf(() -> csv(Input.of(data),
                opt().missingField(MissingField.FAIL).build())));
    }

    @Test
    public void columnOrderAndRename() {
        assertEquals("Ccy,TradeId\nUSD,T1\n", csv(Input.of(List.of(m("id", "T1", "ccy", "USD", "x", 1))),
                opt().columns(List.of("ccy", "id")).headers(Map.of("ccy", "Ccy", "id", "TradeId")).build()));
    }

    @Test
    public void flattenNestedArraysAndClashes() {
        Map<String, Object> row = m("id", "1", "party", m("lei", "549"), "tags", List.of("fx", "spot"),
                "legs", List.of(m("ccy", "USD"), m("ccy", "EUR")), "arr", new Object[]{"p", "q"});
        assertEquals("id,party.lei,tags,legs[0].ccy,legs[1].ccy,arr\n1,549,fx|spot,USD,EUR,p|q\n",
                csv(Input.of(List.of(row))));
        assertEquals("tags[0],tags[1]\nfx,spot\n", csv(Input.of(List.of(m("tags", List.of("fx", "spot")))),
                opt().arrayMode(ArrayMode.INDEX).build()));
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.of(List.of(
                m("a.b", 1, "a", m("b", 2)))))));
        assertEquals(ErrorCode.UNSUPPORTED_VALUE, codeOf(() -> csv(Input.of(List.of(
                m("tags", List.of("a|b", "c")))))));
    }

    @Test
    public void maxColumnsGuard() {
        Map<String, Object> wide = new LinkedHashMap<>();
        for (int i = 0; i < 20; i++) {
            wide.put("c" + i, i);
        }
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.of(List.of(wide)),
                opt().maxColumns(10).build())));
    }

    // ================================================================== JSON and XML files

    @Test
    public void nestedJsonWithRecordPath() throws Exception {
        Path f = file("t.json", "{\"data\":{\"trades\":[{\"id\":\"00123\",\"amount\":1500.50,"
                + "\"big\":12345678901234567890,\"tags\":[\"fx\",\"spot\"]}]}}");
        assertEquals("id,amount,big,tags\n00123,1500.50,12345678901234567890,fx|spot\n",
                csv(Input.file(f), opt().recordPath("data.trades").build()));
        assertEquals(ErrorCode.RECORD_PATH_NOT_FOUND, codeOf(() -> csv(Input.file(f),
                opt().recordPath("data.nope").build())));
    }

    @Test
    public void badJson() throws Exception {
        Path duplicateKey = file("d.json", "[{\"a\":1,\"a\":2}]");
        assertEquals(ErrorCode.PARSE_ERROR, codeOf(() -> csv(Input.file(duplicateKey))));
        Path broken = file("b.json", "[{\"a\":1,}");
        assertEquals(ErrorCode.PARSE_ERROR, codeOf(() -> csv(Input.file(broken))));
    }

    @Test
    public void xmlAttributesRepeatsAndNamespaces() throws Exception {
        Path f = file("t.xml", "<Trades xmlns:a=\"urn:a\">"
                + "<Trade id=\"T1\"><Amount ccy=\"USD\">1500.50</Amount><Leg>A</Leg><Leg>B</Leg>"
                + "<a:Ref>R1</a:Ref></Trade>"
                + "<Trade id=\"T2\"><Amount ccy=\"EUR\">0020</Amount><Leg>C</Leg><a:Ref>R2</a:Ref></Trade>"
                + "</Trades>");
        assertEquals("TradeId,Ccy,Amount,Leg,a:Ref\nT1,USD,1500.50,A|B,R1\nT2,EUR,0020,C,R2\n",
                csv(Input.file(f), opt().recordPath("Trade")
                        .columns(List.of("@id", "Amount.@ccy", "Amount.#text", "Leg", "a:Ref"))
                        .headers(Map.of("@id", "TradeId", "Amount.@ccy", "Ccy", "Amount.#text", "Amount"))
                        .build()));
    }

    @Test
    public void xmlSafetyLimits() throws Exception {
        Path xxe = file("x.xml", "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY x SYSTEM "
                + "\"file:///etc/passwd\">]><r><a>&x;</a></r>");
        assertEquals(ErrorCode.PARSE_ERROR, codeOf(() -> csv(Input.file(xxe))));
        Path deep = file("deep.xml", "<a><b><c><d>1</d></c></b></a>");
        assertEquals(ErrorCode.PARSE_ERROR, codeOf(() -> csv(Input.file(deep), opt().maxXmlDepth(2).build())));
        Path big = file("big.xml", "<r><a>1</a></r>");
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.file(big), opt().maxInputMegabytes(0).build())));
    }

    @Test
    public void unsupportedAndMissingFiles() throws Exception {
        Path txt = file("t.txt", "x");
        assertEquals(ErrorCode.UNSUPPORTED_INPUT, codeOf(() -> csv(Input.file(txt))));
        assertEquals(ErrorCode.FILE_NOT_FOUND, codeOf(() -> csv(Input.file(tmp.getRoot().toPath()
                .resolve("none.json")))));
    }

    // ================================================================== output file and profile

    @Test
    public void fileOutputCountsOverwriteAndProfile() throws Exception {
        Path out = tmp.getRoot().toPath().resolve("out/x.csv");
        ExportResult r = exporter.toFile(Input.of(List.of("a", "b")), out, LF);
        assertEquals("input=2, written=2, skipped=0", r.summary().replaceAll(", file=.*", ""));
        assertTrue(r.isComplete());
        assertEquals(ErrorCode.FILE_EXISTS, codeOf(() -> exporter.toFile(Input.of(List.of("c")), out, LF)));
        assertEquals("value\na\nb\n", Files.readString(out));

        Path profile = file("p.json", "{\"valueColumn\":\"Id\",\"overwrite\":true,"
                + "\"settings\":{\"delimiter\":\";\",\"lineEnding\":\"LF\"}}");
        exporter.toFile(Input.of(List.of("c")), out, ExportOptions.fromJson(profile));
        assertEquals("Id\nc\n", Files.readString(out));
        Path typo = file("typo.json", "{\"recordPth\":\"x\"}");
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> ExportOptions.fromJson(typo)));
    }

    @Test
    public void failedExportLeavesNoFileBehind() throws Exception {
        Path out = tmp.getRoot().toPath().resolve("fail.csv");
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, codeOf(() -> exporter.toFile(
                Input.of(List.of(List.of("a", "b"), List.of(1))), out, LF)));
        assertFalse(Files.exists(out));
        try (var files = Files.list(tmp.getRoot().toPath())) {
            assertEquals(0, files.filter(p -> p.toString().endsWith(".tmp")).count());
        }
    }

    // ================================================================== Excel input

    private Path excel(String name, boolean xlsx) throws Exception {
        Path f = tmp.getRoot().toPath().resolve(name);
        try (Workbook wb = xlsx ? new XSSFWorkbook() : new HSSFWorkbook();
             OutputStream out = Files.newOutputStream(f)) {
            Sheet s = wb.createSheet("Trades");
            String[] headers = {"Id", "Amount", "TradeDate", "Total", "BigId", "Note"};
            Row h = s.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                h.createCell(i).setCellValue(headers[i]);
            }
            Row r = s.createRow(1);
            style(wb, r.createCell(0), "00000").setCellValue(123);
            style(wb, r.createCell(1), "0.00").setCellValue(1500.5);
            style(wb, r.createCell(2), "d/m/yy").setCellValue(LocalDate.of(2026, 11, 3));
            r.createCell(3).setCellFormula("B2*2");
            r.createCell(4).setCellValue(12345678901234d);
            Row r4 = s.createRow(3);                                       // row 3 left blank
            r4.createCell(0).setCellValue("00456");
            r4.createCell(5).setCellValue("=cmd");
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.write(out);
        }
        return f;
    }

    private static Cell style(Workbook wb, Cell cell, String format) {
        CellStyle st = wb.createCellStyle();
        st.setDataFormat(wb.createDataFormat().getFormat(format));
        cell.setCellStyle(st);
        return cell;
    }

    private static final String EXCEL_CSV = "Id,Amount,TradeDate,Total,BigId,Note\n"
            + "00123,1500.50,2026-11-03,3001,12345678901234,\n00456,,,,,'=cmd\n";

    @Test
    public void xlsxToCsv() throws Exception {
        Path f = excel("t.xlsx", true);
        assertEquals(EXCEL_CSV, csv(Input.file(f), opt().excelSheet("Trades").build()));
        assertEquals("TradeId,Amount\n00123,1500.50\n00456,\n", csv(Input.file(f),
                opt().columns(List.of("Id", "Amount")).headers(Map.of("Id", "TradeId")).build()));
        assertEquals("TradeDate\n03/11/2026\n\"\"\n", csv(Input.file(f),
                opt().datePattern("dd/MM/yyyy").columns(List.of("TradeDate")).build()));
    }

    @Test
    public void xlsToCsvGivesTheSameResult() throws Exception {
        assertEquals(EXCEL_CSV, csv(Input.file(excel("t.xls", false))));
    }

    @Test
    public void excelErrors() throws Exception {
        Path f = excel("t.xlsx", true);
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.file(f), opt().excelSheet("Nope").build())));
        assertEquals(ErrorCode.COLUMN_NOT_FOUND, codeOf(() -> csv(Input.file(f),
                opt().columns(List.of("Id", "Missing")).build())));
        Path out = tmp.getRoot().toPath().resolve("x.csv");
        ExportResult r = exporter.toFile(Input.file(f), out, LF);
        assertEquals("input=2, written=2, skipped=0", r.summary().replaceAll(", file=.*", ""));
        assertEquals(2, new CSVManager().countRows(out.toString()));
    }

    @Test
    public void excelNumberFormatsTimesErrorCellsAndWideRows() throws Exception {
        Path f = tmp.getRoot().toPath().resolve("e.xlsx");
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(f)) {
            Sheet s = wb.createSheet("S");
            String[] headers = {"Currency", "Thousands", "Percent", "Time", "Negative"};
            Row h = s.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                h.createCell(i).setCellValue(headers[i]);
            }
            Row r = s.createRow(1);
            style(wb, r.createCell(0), "\"$\"#,##0.00").setCellValue(1500.5);
            style(wb, r.createCell(1), "#,##0").setCellValue(1234567);
            style(wb, r.createCell(2), "0.0%").setCellValue(0.125);
            style(wb, r.createCell(3), "hh:mm").setCellValue(0.6);
            style(wb, r.createCell(4), "#,##0.00;(#,##0.00)").setCellValue(-1500.5);
            Row bad = s.createRow(2);
            bad.createCell(0).setCellFormula("NA()");
            Row wide = s.createRow(3);
            wide.createCell(0).setCellValue("x");
            wide.createCell(7).setCellValue("beyond header");
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.write(out);
        }
        ExportOptions skip = opt().errorMode(ErrorMode.SKIP_AND_REPORT).build();
        StringWriter plain = new StringWriter();
        ExportResult r = exporter.write(Input.file(f), plain, skip);
        assertEquals("Currency,Thousands,Percent,Time,Negative\n1500.50,1234567,0.125,14:24,-1500.50\n",
                plain.toString());
        assertEquals("input=3, written=1, skipped=2", r.summary());
        assertEquals(ErrorCode.UNSUPPORTED_VALUE, r.skipped().get(0).code());
        assertEquals(3, r.skipped().get(0).index());                       // Excel row number
        assertEquals(ErrorCode.ROW_WIDTH_MISMATCH, r.skipped().get(1).code());

        StringWriter displayed = new StringWriter();
        exporter.write(Input.file(f), displayed, skip.toBuilder().excelNumbers(ExcelNumbers.DISPLAYED).build());
        assertTrue(displayed.toString().contains("$1,500.50"));
        assertTrue(displayed.toString().contains("12.5%"));
        assertEquals(ErrorCode.UNSUPPORTED_VALUE, codeOf(() -> csv(Input.file(f))));
    }

    @Test
    public void excelHeaderOnlyAndEmptyHeader() throws Exception {
        Path headerOnly = tmp.getRoot().toPath().resolve("h.xlsx");
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(headerOnly)) {
            Row h = wb.createSheet("S").createRow(0);
            h.createCell(0).setCellValue("Id");
            h.createCell(1).setCellValue("Ccy");
            wb.write(out);
        }
        assertEquals("Id,Ccy\n", csv(Input.file(headerOnly)));
        Path noHeader = tmp.getRoot().toPath().resolve("n.xlsx");
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(noHeader)) {
            wb.createSheet("S").createRow(3).createCell(0).setCellValue("data only");
            wb.write(out);
        }
        assertEquals(ErrorCode.INVALID_INPUT, codeOf(() -> csv(Input.file(noHeader))));
    }
}
