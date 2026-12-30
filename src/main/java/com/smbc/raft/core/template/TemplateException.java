package com.smbc.raft.core.template;

/**
 * Raised when a template cannot be located, parsed, or processed.
 */
public class TemplateException extends Exception {

    public TemplateException(String message) {
        super(message);
    }

    public TemplateException(String message, Throwable cause) {
        super(message, cause);
    }
}
