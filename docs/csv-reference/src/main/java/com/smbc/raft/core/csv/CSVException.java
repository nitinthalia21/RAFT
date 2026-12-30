package com.smbc.raft.core.csv;

/**
 * Unchecked exception for every CSV failure.
 * The two original constructors are unchanged; the error code is an addition.
 */
public class CSVException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Stable codes, so callers and tests can branch without parsing messages. */
    public enum ErrorCode {
        GENERAL, INVALID_INPUT, UNSUPPORTED_INPUT, FILE_NOT_FOUND, FILE_EXISTS, READ_ERROR,
        WRITE_ERROR, PARSE_ERROR, COLUMN_NOT_FOUND, ROW_OUT_OF_BOUNDS, ROW_WIDTH_MISMATCH,
        RECORD_PATH_NOT_FOUND, UNSUPPORTED_SHAPE, UNSUPPORTED_VALUE, MISSING_FIELD,
        UNSAFE_VALUE, ROW_COUNT_MISMATCH
    }

    private final ErrorCode code;

    public CSVException(String message) {
        this(ErrorCode.GENERAL, message);
    }

    public CSVException(String message, Throwable cause) {
        this(ErrorCode.GENERAL, message, cause);
    }

    public CSVException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public CSVException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
