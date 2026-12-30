package com.smbc.raft.core.csv;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.BOMInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.temporal.TemporalAccessor;
import java.util.List;

public final class CSVUtils {

    private static final Logger LOG = LoggerFactory.getLogger(CSVUtils.class);

    private CSVUtils() {
    }

    // ------------------------------------------------------------------ formats (single place)

    /** All CSV files are read and written as UTF-8. */
    public static final Charset CHARSET = StandardCharsets.UTF_8;

    /** Read format (comma, double quote): first line is the header, not returned as a record. */
    public static CSVFormat readFormat() {
        return CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
    }

    /** Write format (comma, double quote, CRLF); headers == null means no header line. */
    public static CSVFormat writeFormat(List<String> headers) {
        CSVFormat.Builder builder = CSVFormat.DEFAULT.builder();
        if (headers != null) {
            builder.setHeader(headers.toArray(new String[0]));
        }
        return builder.get();
    }

    // ------------------------------------------------------------------ read

    /** Skips a UTF-8 byte-order mark, so files saved from Excel keep their first column name. */
    public static CSVParser loadParser(Path csvPath) {
        Reader reader = null;
        try {
            reader = new InputStreamReader(BOMInputStream.builder().setPath(csvPath).get(), CHARSET);
            return readFormat().parse(reader);
        } catch (IOException e) {
            IOUtils.closeQuietly(reader);
            throw new CSVException("Unable to read CSV file : " + csvPath, e);
        }
    }

    // ------------------------------------------------------------------ write

    /** headers == null means no header line (used by appendRow). */
    public static CSVPrinter createPrinter(Writer writer, List<String> headers) throws IOException {
        return new CSVPrinter(writer, writeFormat(headers));
    }

    /**
     * Unique temp file next to the original (same folder, so the final move stays on one disk).
     * A leftover "file.csv.tmp" from an earlier failed run can no longer be picked up by mistake.
     */
    public static Path createTempFile(Path originalFile) {
        Path file = originalFile.toAbsolutePath();
        try {
            return Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
        } catch (IOException e) {
            throw new CSVException("Failed to create temp file for " + file, e);
        }
    }

    public static void replaceOriginalFile(Path tempFile, Path originalFile) {
        try {
            try {
                Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new CSVException("Failed to replace original CSV file", e);
        }
    }

    public static void deleteTempFile(Path tempFile) {
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            LOG.warn("Could not delete temp file {}", tempFile, e);
        }
    }

    // ------------------------------------------------------------------ values

    /**
     * Turns one value into CSV text without changing it:
     * "00123" stays 00123, 1500.50 stays 1500.50, 1.0E10 becomes 10000000000,
     * dates become ISO-8601 (2026-11-03), null becomes an empty cell.
     */
    public static String toText(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String) {
            return (String) value;
        }
        if (value instanceof BigDecimal) {
            return ((BigDecimal) value).toPlainString();
        }
        if (value instanceof Double && Double.isFinite((Double) value)) {
            return BigDecimal.valueOf((Double) value).toPlainString();
        }
        if (value instanceof Float && Float.isFinite((Float) value)) {
            return new BigDecimal(value.toString()).toPlainString();
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Character) {
            return value.toString();
        }
        if (value instanceof Enum) {
            return ((Enum<?>) value).name();
        }
        if (value instanceof java.sql.Date) {
            return ((java.sql.Date) value).toLocalDate().toString();
        }
        if (value instanceof java.sql.Time) {
            return ((java.sql.Time) value).toLocalTime().toString();
        }
        if (value instanceof java.util.Date) {
            return ((java.util.Date) value).toInstant().toString();
        }
        if (value instanceof TemporalAccessor) {
            return value.toString();
        }
        throw new CSVException("Unsupported value type " + value.getClass().getName()
                + " : convert it to a String, number or date first");
    }

    // ------------------------------------------------------------------ package helpers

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
