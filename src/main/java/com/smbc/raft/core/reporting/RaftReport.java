package com.smbc.raft.core.reporting;

import io.cucumber.java.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Everything that writes to the step that is running, and the scenario it belongs to.
 * <p>
 * Step definitions and framework code call {@link #log(String)} and {@link #attach(byte[], String, String)};
 * whatever they write appears under the current step in both the Extent and the Masterthought
 * report, for UI and API scenarios alike, with no tag anywhere. Outside a scenario (e.g. a unit
 * test) messages go to the log file instead.
 * <p>
 * The scenario itself is held per thread: Cucumber runs each scenario, with all its hooks and steps,
 * on one thread, so a ThreadLocal is correct for parallel execution. {@code Hooks} sets it before
 * the first hook of a scenario and clears it after the last, so a pooled thread never sees the
 * previous scenario.
 */
public final class RaftReport {

    private static final Logger LOG = LoggerFactory.getLogger(RaftReport.class);
    private static final ThreadLocal<Scenario> CURRENT = new ThreadLocal<>();

    private RaftReport() {
    }

    /** Called by {@code Hooks} at the start of a scenario. */
    public static void beginScenario(Scenario scenario) {
        CURRENT.set(scenario);
    }

    /** The scenario running on this thread, or null outside a scenario. */
    public static Scenario currentScenario() {
        return CURRENT.get();
    }

    /** Called by {@code Hooks} once a scenario and all its hooks have finished. */
    public static void endScenario() {
        CURRENT.remove();
    }

    /** Adds a line of text to the current step. */
    public static void log(String message) {
        Scenario scenario = currentScenario();
        if (scenario != null) {
            scenario.log(message);
        } else {
            LOG.info(message);
        }
    }

    /** Adds a file (PDF, JSON, spreadsheet...) to the current step. */
    public static void attach(byte[] data, String mediaType, String name) {
        Scenario scenario = currentScenario();
        if (scenario != null && data != null) {
            scenario.attach(data, mediaType, name);
        }
    }

    /** Adds a PNG image to the current step. It is always shown, whatever the screenshot settings say. */
    public static void attachImage(byte[] png, String name) {
        attach(png, "image/png", name);
    }
}
