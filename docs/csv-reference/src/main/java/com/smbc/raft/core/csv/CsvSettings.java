package com.smbc.raft.core.csv;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.nio.charset.Charset;
import java.util.List;

/**
 * Every CSV format setting in one immutable object. DEFAULT behaves like the original code
 * (comma, double quote, CRLF, UTF-8). Can be built in code or loaded from JSON.
 */
@Value
@Builder(toBuilder = true)
@Jacksonized
public class CsvSettings {

    public static final CsvSettings DEFAULT = CsvSettings.builder().build();

    public enum LineEnding {
        CRLF("\r\n"), LF("\n");

        private final String value;

        LineEnding(String value) {
            this.value = value;
        }

        public String value() {
            return value;
        }
    }

    // ---- writing and reading
    @Builder.Default char delimiter = ',';
    @Builder.Default char quote = '"';
    @Builder.Default LineEnding lineEnding = LineEnding.CRLF;
    @Builder.Default String encoding = "UTF-8";
    @Builder.Default String nullValue = "";          // text written for null values
    @Builder.Default boolean writeBom = false;       // true = Excel-friendly UTF-8
    // ---- reading only
    @Builder.Default boolean trimValues = false;
    @Builder.Default boolean ignoreHeaderCase = false;
    @Builder.Default boolean ignoreEmptyLines = true;
    Character commentMarker;                         // for example '#'; null = no comments

    public Charset charset() {
        return Charset.forName(encoding);
    }

    /** Format for reading: first line is the header, duplicate headers are rejected. */
    public CSVFormat readFormat() {
        CSVFormat.Builder builder = base()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
                .setTrim(trimValues)
                .setIgnoreHeaderCase(ignoreHeaderCase)
                .setIgnoreEmptyLines(ignoreEmptyLines);
        if (commentMarker != null) {
            builder.setCommentMarker(commentMarker);
        }
        return builder.get();
    }

    /** Format for writing; headers == null means no header line (append, streaming). */
    public CSVFormat writeFormat(List<String> headers) {
        CSVFormat.Builder builder = base();
        if (headers != null) {
            builder.setHeader(headers.toArray(String[]::new));
        }
        return builder.get();
    }

    private CSVFormat.Builder base() {
        return CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setQuote(quote)
                .setRecordSeparator(lineEnding.value());
    }
}
