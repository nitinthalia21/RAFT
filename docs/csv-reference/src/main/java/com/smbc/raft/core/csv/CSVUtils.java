package com.smbc.raft.core.csv;

import com.smbc.raft.core.csv.CSVException.ErrorCode;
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
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Shared CSV helpers. Original method signatures are kept; new overloads add settings. */
public final class CSVUtils {

    private static final Logger LOG = LoggerFactory.getLogger(CSVUtils.class);

    /** Writes CSV content to the writer it is given. */
    @FunctionalInterface
    public interface WriteAction<T> {
        T write(Writer writer) throws IOException;
    }

    private CSVUtils() {
    }

    // ------------------------------------------------------------------ read

    /** Original signature. Default settings; a UTF-8 byte-order mark is now skipped. */
    public static CSVParser loadParser(Path csvPath) {
        return loadParser(csvPath, CsvSettings.DEFAULT);
    }

    public static CSVParser loadParser(Path csvPath, CsvSettings settings) {
        Reader reader = null;
        try {
            reader = new InputStreamReader(
                    BOMInputStream.builder().setPath(csvPath).get(), settings.charset());
            return settings.readFormat().parse(reader);
        } catch (IOException | IllegalArgumentException e) {
            IOUtils.closeQuietly(reader);
            throw new CSVException(ErrorCode.READ_ERROR,
                    "Unable to read CSV file : " + csvPath + " (" + e.getMessage() + ")", e);
        }
    }

    // ------------------------------------------------------------------ write

    /** Original signature, original behaviour (comma, CRLF). */
    public static CSVPrinter createPrinter(Writer writer, List<String> headers) throws IOException {
        return createPrinter(writer, headers, CsvSettings.DEFAULT);
    }

    /** New: delimiter, quote and line ending from settings; headers == null = no header line. */
    public static CSVPrinter createPrinter(Writer writer, List<String> headers, CsvSettings settings)
            throws IOException {
        return new CSVPrinter(writer, settings.writeFormat(headers));
    }

    /**
     * New: writes to a unique temp file next to the target, then moves it into place.
     * The target is never left half-written; the temp file is always cleaned up.
     */
    public static <T> T writeSafely(Path target, boolean overwrite, CsvSettings settings,
                                    WriteAction<T> action) {
        Path file = target.toAbsolutePath().normalize();
        if (!overwrite && Files.exists(file)) {
            throw new CSVException(ErrorCode.FILE_EXISTS,
                    "Target already exists and overwrite is false: " + file);
        }
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            temp = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
            T result;
            try (Writer writer = Files.newBufferedWriter(temp, settings.charset())) {
                if (settings.isWriteBom()) {
                    writer.write('﻿');
                }
                result = action.write(writer);
            }
            replaceOriginalFile(temp, file);
            return result;
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR, "Failed to write " + file, e);
        } finally {
            if (temp != null) {
                deleteTempFile(temp);             // no-op after a successful move
            }
        }
    }

    /** Original signature. Now atomic where the file system supports it. */
    public static void replaceOriginalFile(Path tempFile, Path originalFile) {
        try {
            try {
                Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, originalFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new CSVException(ErrorCode.WRITE_ERROR,
                    "Failed to replace original CSV file " + originalFile, e);
        }
    }

    /** Original signature. Failures are now logged instead of silently ignored. */
    public static void deleteTempFile(Path tempFile) {
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            LOG.warn("Could not delete temp file {}", tempFile, e);
        }
    }

    // ------------------------------------------------------------------ package helpers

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
