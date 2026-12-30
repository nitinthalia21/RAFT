package com.smbc.raft.core.reporting;

import com.smbc.raft.core.reporting.context.ScenarioContext;
import io.cucumber.java.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Step-level logging for step definitions and framework code. Whatever is written here appears
 * under the step that is running, in both the Extent and the Masterthought report, for UI and API
 * scenarios alike. Outside a scenario (e.g. a unit test) messages go to the log file instead.
 */
public final class RaftReport {

    private static final Logger LOG = LoggerFactory.getLogger(RaftReport.class);

    private RaftReport() {
    }

    /** Adds a line of text to the current step. */
    public static void log(String message) {
        Scenario scenario = ScenarioContext.get();
        if (scenario != null) {
            scenario.log(message);
        } else {
            LOG.info(message);
        }
    }

    /** Adds a file (PDF, JSON, spreadsheet...) to the current step. */
    public static void attach(byte[] data, String mediaType, String name) {
        Scenario scenario = ScenarioContext.get();
        if (scenario != null && data != null) {
            scenario.attach(data, mediaType, name);
        }
    }

    /** Adds a PNG image to the current step. It is always shown, whatever the screenshot filters say. */
    public static void attachImage(byte[] png, String name) {
        attach(png, "image/png", name);
    }
}
