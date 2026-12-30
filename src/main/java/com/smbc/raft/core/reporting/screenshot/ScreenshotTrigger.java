package com.smbc.raft.core.reporting.screenshot;

import java.util.Arrays;
import java.util.Optional;

/**
 * Why a screenshot was taken. The label is the attachment name in every report, which is how
 * each report recognises a screenshot and applies its own ScreenshotPolicy and ScreenshotPhases.
 */
public enum ScreenshotTrigger {
    PRE_STEP("Screenshot - pre step"),
    POST_STEP("Screenshot - post step"),
    FAILED_STEP("Screenshot - failed step");

    private final String label;

    ScreenshotTrigger(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The trigger whose label is {@code attachmentName}; empty for any other attachment. */
    public static Optional<ScreenshotTrigger> fromLabel(String attachmentName) {
        return Arrays.stream(values()).filter(trigger -> trigger.label.equals(attachmentName)).findFirst();
    }
}
