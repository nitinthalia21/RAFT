package com.smbc.raft.core.csv.export;

import com.smbc.raft.core.csv.CSVException.ErrorCode;

import java.nio.file.Path;
import java.util.List;

/** Outcome of one export: counts, columns written, skipped records and the output file. */
public record ExportResult(int inputRecords, int writtenRows, List<String> columns,
                           List<RecordError> skipped, Path output) {

    /**
     * One skipped record. index = 0-based record index, or the Excel row number for Excel input.
     */
    public record RecordError(int index, ErrorCode code, String message) {
    }

    /** True when every input record was written. */
    public boolean isComplete() {
        return skipped.isEmpty() && writtenRows == inputRecords;
    }

    public String summary() {
        return "input=" + inputRecords + ", written=" + writtenRows + ", skipped=" + skipped.size()
                + (output == null ? "" : ", file=" + output);
    }

    ExportResult withOutput(Path path) {
        return new ExportResult(inputRecords, writtenRows, columns, skipped, path);
    }
}
