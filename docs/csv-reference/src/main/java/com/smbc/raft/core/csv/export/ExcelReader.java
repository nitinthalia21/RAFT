package com.smbc.raft.core.csv.export;

import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CSVException.ErrorCode;
import com.smbc.raft.core.csv.export.ExportOptions.ExcelNumbers;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Excel input. .xlsx is streamed row by row (any size); .xls (max 65,536 rows) is loaded.
 * Rows are pushed to a RowSink as soon as they are read.
 */
final class ExcelReader {

    /** Excel error value such as #N/A or #DIV/0!; the exporter rejects the record. */
    record CellError(String code) {
    }

    interface RowSink {
        void headers(List<String> names);

        void row(int excelRow, Map<String, Object> values);

        void reject(int excelRow, ErrorCode code, String message);
    }

    private ExcelReader() {
    }

    static void read(Path file, ExportOptions o, RowSink sink) {
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            readXlsx(file, o, sink);
        } else {
            readXls(file, o, sink);
        }
    }

    // ------------------------------------------------------------------ .xlsx (streaming)

    private static void readXlsx(Path file, ExportOptions o, RowSink sink) {
        try (OPCPackage pkg = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
            XSSFReader reader = new XSSFReader(pkg);
            ReadOnlySharedStringsTable strings = new ReadOnlySharedStringsTable(pkg);
            StylesTable styles = reader.getStylesTable();
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            while (sheets.hasNext()) {
                try (InputStream sheet = sheets.next()) {
                    if (o.getExcelSheet() == null || o.getExcelSheet().equals(sheets.getSheetName())) {
                        RowCollector rows = new RowCollector(o.getExcelHeaderRow(), sink);
                        XMLReader parser = XMLHelper.newXMLReader();        // hardened SAX parser
                        parser.setContentHandler(new XSSFSheetXMLHandler(styles, strings,
                                new StreamingAdapter(rows), new CellFormatter(o), false));
                        parser.parse(new InputSource(sheet));               // false = saved results
                        rows.finish(file);
                        return;
                    }
                }
            }
            throw sheetNotFound(o, file);
        } catch (CSVException e) {
            throw e;
        } catch (Exception e) {
            throw new CSVException(ErrorCode.PARSE_ERROR, "Cannot read Excel file " + file
                    + " (corrupt, password protected or not .xlsx): " + e.getMessage(), e);
        }
    }

    /** Adapts POI's streaming callbacks to the shared RowCollector. */
    private static final class StreamingAdapter implements SheetContentsHandler {
        private final RowCollector rows;

        StreamingAdapter(RowCollector rows) {
            this.rows = rows;
        }

        @Override
        public void startRow(int rowNum) {
            rows.startRow();
        }

        @Override
        public void endRow(int rowNum) {
            rows.endRow(rowNum);
        }

        @Override
        public void cell(String ref, String value, XSSFComment comment) {
            if (ref == null) {
                return;
            }
            Object cellValue = value != null && value.startsWith("ERROR:")
                    ? new CellError(value.substring("ERROR:".length())) : value;
            rows.cell(new CellReference(ref).getCol(), cellValue);
        }
    }

    // ------------------------------------------------------------------ .xls (loaded)

    private static void readXls(Path file, ExportOptions o, RowSink sink) {
        try (Workbook workbook = WorkbookFactory.create(file.toFile(), null, true)) {
            Sheet sheet = o.getExcelSheet() == null ? workbook.getSheetAt(0)
                    : workbook.getSheet(o.getExcelSheet());
            if (sheet == null) {
                throw sheetNotFound(o, file);
            }
            CellFormatter formatter = new CellFormatter(o);
            RowCollector rows = new RowCollector(o.getExcelHeaderRow(), sink);
            for (Row row : sheet) {
                rows.startRow();
                for (Cell cell : row) {
                    rows.cell(cell.getColumnIndex(), value(cell, formatter));
                }
                rows.endRow(row.getRowNum());
            }
            rows.finish(file);
        } catch (CSVException e) {
            throw e;
        } catch (EncryptedDocumentException e) {
            throw new CSVException(ErrorCode.PARSE_ERROR, "Excel file is password protected: "
                    + file, e);
        } catch (Exception e) {
            throw new CSVException(ErrorCode.PARSE_ERROR, "Cannot read Excel file " + file + ": "
                    + e.getMessage(), e);
        }
    }

    private static Object value(Cell cell, CellFormatter formatter) {
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType() : cell.getCellType();    // saved result
        return switch (type) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> formatter.formatRawCellContents(cell.getNumericCellValue(),
                    cell.getCellStyle().getDataFormat(), cell.getCellStyle().getDataFormatString());
            case BOOLEAN -> cell.getBooleanCellValue() ? "TRUE" : "FALSE";
            case ERROR -> new CellError(FormulaError.forInt(cell.getErrorCellValue()).getString());
            default -> null;                                               // BLANK
        };
    }

    // ------------------------------------------------------------------ shared

    private static CSVException sheetNotFound(ExportOptions o, Path file) {
        return new CSVException(ErrorCode.INVALID_INPUT,
                "Sheet '" + o.getExcelSheet() + "' not found in " + file);
    }

    /** Collects one row's cells, builds the header, rejects bad rows, skips blank rows. */
    private static final class RowCollector {
        private final int headerRow;
        private final RowSink sink;
        private final Map<Integer, Object> cells = new TreeMap<>();
        private List<String> headers;

        RowCollector(int headerRow, RowSink sink) {
            this.headerRow = headerRow;
            this.sink = sink;
        }

        void startRow() {
            cells.clear();
        }

        void cell(int column, Object value) {
            cells.put(column, value);
        }

        void endRow(int rowNum) {
            if (rowNum < headerRow) {
                return;
            }
            if (rowNum == headerRow) {
                headers = toHeaders();
                sink.headers(headers);
                return;
            }
            if (headers == null) {
                throw new CSVException(ErrorCode.INVALID_INPUT,
                        "Header row " + (headerRow + 1) + " is empty or missing");
            }
            if (cells.values().stream().allMatch(ExcelReader::isBlank)) {
                return;                                                    // blank row
            }
            int excelRow = rowNum + 1;
            for (Map.Entry<Integer, Object> extra : cells.entrySet()) {
                if (extra.getKey() >= headers.size() && !isBlank(extra.getValue())) {
                    sink.reject(excelRow, ErrorCode.ROW_WIDTH_MISMATCH, "Excel row " + excelRow
                            + " has a value in column "
                            + CellReference.convertNumToColString(extra.getKey())
                            + ", beyond the last header column");
                    return;
                }
            }
            Map<String, Object> row = new LinkedHashMap<>();
            for (int c = 0; c < headers.size(); c++) {
                row.put(headers.get(c), cells.get(c));                     // missing cell -> null
            }
            sink.row(excelRow, row);
        }

        void finish(Path file) {
            if (headers == null) {
                throw new CSVException(ErrorCode.INVALID_INPUT, "Header row " + (headerRow + 1)
                        + " is empty or missing in " + file);
            }
        }

        private List<String> toHeaders() {
            int last = cells.keySet().stream().mapToInt(Integer::intValue).max().orElse(-1);
            List<String> names = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int c = 0; c <= last; c++) {
                Object value = cells.get(c);
                String name = value instanceof String s ? s.trim() : null;
                if (name == null || name.isEmpty() || !seen.add(name)) {
                    throw new CSVException(ErrorCode.INVALID_INPUT, "Blank or duplicate header in "
                            + "column " + CellReference.convertNumToColString(c) + ": '" + value + "'");
                }
                names.add(name);
            }
            return names;
        }
    }

    private static boolean isBlank(Object value) {
        return value == null || (value instanceof String s && s.isBlank());
    }

    /**
     * Turns a numeric cell into text without changing the number:
     * leading-zero formats keep their zeros, dates become ISO (or datePattern), time-only
     * cells become HH:mm, General never uses E notation, and with PLAIN the currency,
     * thousands and percent decorations are removed.
     */
    static final class CellFormatter extends DataFormatter {
        private final DateTimeFormatter pattern;
        private final boolean plain;

        CellFormatter(ExportOptions o) {
            super(Locale.ROOT);
            this.pattern = o.getDatePattern() == null ? null
                    : DateTimeFormatter.ofPattern(o.getDatePattern());
            this.plain = o.getExcelNumbers() == ExcelNumbers.PLAIN;
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex, String formatString) {
            if (DateUtil.isADateFormat(formatIndex, formatString) && DateUtil.isValidExcelDate(value)) {
                return date(value);
            }
            if (formatString == null || "General".equalsIgnoreCase(formatString)) {
                return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
            }
            if (plain && isDecorated(formatString)) {
                return plainNumber(value, formatString);
            }
            return super.formatRawCellContents(value, formatIndex, formatString);
        }

        private String date(double value) {
            LocalDateTime time = DateUtil.getLocalDateTime(value);
            if (pattern != null) {
                return pattern.format(time);
            }
            if (value < 1) {
                return time.toLocalTime().toString();                      // time-only cell
            }
            return value == Math.floor(value) ? time.toLocalDate().toString() : time.toString();
        }

        /** Currency symbol, quoted literal, thousands separator or percent. */
        private static boolean isDecorated(String format) {
            String section = format.split(";", -1)[0];
            return section.contains(",") || section.contains("%") || section.contains("\"")
                    || section.contains("[$") || section.matches(".*[$€£¥].*");
        }

        private static String plainNumber(double value, String format) {
            BigDecimal number = BigDecimal.valueOf(value).stripTrailingZeros();
            String section = format.split(";", -1)[0];
            if (section.contains("%")) {
                return number.toPlainString();                             // 12.5% -> 0.125
            }
            int minDecimals = 0;
            int dot = section.indexOf('.');
            for (int i = dot + 1; dot >= 0 && i < section.length() && section.charAt(i) == '0'; i++) {
                minDecimals++;
            }
            int scale = Math.max(minDecimals, Math.max(number.scale(), 0));
            return number.setScale(scale, RoundingMode.UNNECESSARY).toPlainString();
        }
    }
}
