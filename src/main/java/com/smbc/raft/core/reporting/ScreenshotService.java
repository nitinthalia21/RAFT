package com.smbc.raft.core.reporting;

import com.microsoft.playwright.Page;
import com.smbc.raft.core.reporting.ScreenshotSettings.Trigger;
import com.smbc.raft.core.session.SessionDataManager;
import io.cucumber.java.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Takes the screenshots the enabled reports ask for, for every scenario, with no tag needed. Each
 * screenshot is taken once and attached to the scenario under its {@link Trigger#label()};
 * Extent and Masterthought then each show only the ones their own settings want, so two reports
 * never cost two screenshots.
 * <p>
 * A screenshot before a step can only be labelled once the step has finished, as nothing knows
 * beforehand whether the step is going to fail, so the image is held until {@code @AfterStep} and
 * then either attached or dropped. Scenarios without an open browser page (API, DB, file tests) are
 * skipped: the check is a plain lookup that never starts a browser. Steps skipped after a failure
 * get nothing. A screenshot problem is logged and noted on the step; it never fails the test.
 * <p>
 * State is kept per scenario id and only ever touched by that scenario's own thread, so parallel
 * scenarios do not interfere; {@link #scenarioFinished(Scenario)} releases it.
 */
public final class ScreenshotService {

    private static final Logger LOG = LoggerFactory.getLogger(ScreenshotService.class);
    private static final String PNG = "image/png";

    private static final Map<String, ScenarioState> STATE = new ConcurrentHashMap<>();

    private ScreenshotService() {
    }

    /** Called from {@code @BeforeStep}: holds back the image of the step that is about to run. */
    public static void beforeStep(Scenario scenario) {
        ReportConfig config = ReportConfig.get();
        if (scenario.isFailed() || !config.capturesBeforeStep()) {
            return;
        }
        state(scenario).beforeStep = capture(scenario);
    }

    /** Called from {@code @AfterStep}: attaches what this step earned, now that its result is known. */
    public static void afterStep(Scenario scenario) {
        ReportConfig config = ReportConfig.get();
        if (config.capturesNothing()) {
            return;
        }
        ScenarioState state = state(scenario);
        boolean scenarioFailed = scenario.isFailed();
        boolean failureAlreadyReported = state.failureReported;
        state.failureReported |= scenarioFailed;
        byte[] beforeStep = state.takeBeforeStep();

        for (Trigger trigger : triggers(config, scenarioFailed, failureAlreadyReported)) {
            byte[] png = trigger.preStep() ? beforeStep : capture(scenario);
            if (png != null) {
                scenario.attach(png, PNG, trigger.label());
            }
        }
    }

    /** Called from {@code @After}: releases this scenario's state, the held image included. */
    public static void scenarioFinished(Scenario scenario) {
        STATE.remove(scenario.getId());
    }

    /**
     * The screenshots to attach to the step that has just finished: the whole decision, as a pure
     * function of the settings and the scenario's state, unit-tested on its own.
     * <ul>
     *   <li>the step passed: the plain before/after triggers, if any report shows them;</li>
     *   <li>the step is the one that failed ({@code scenarioFailed}, nothing reported yet): the
     *       failed-step triggers, which is where FAILED_SCENARIO gets its screenshots;</li>
     *   <li>a step Cucumber skipped after the failure ({@code failureAlreadyReported}): nothing.</li>
     * </ul>
     */
    static List<Trigger> triggers(ReportConfig config, boolean scenarioFailed, boolean failureAlreadyReported) {
        if (scenarioFailed && failureAlreadyReported) {
            return List.of();
        }
        List<Trigger> triggers = new ArrayList<>(2);
        Trigger before = Trigger.of(true, scenarioFailed);
        if (config.captures(before)) {
            triggers.add(before);
        }
        Trigger after = Trigger.of(false, scenarioFailed);
        if (config.captures(after)) {
            triggers.add(after);
        }
        return triggers;
    }

    /** The screenshot of the current browser page, or null when this scenario has no page open. */
    private static byte[] capture(Scenario scenario) {
        Page page = currentPage();
        if (page == null) {
            return null;
        }
        try {
            return page.screenshot();
        } catch (RuntimeException e) {
            LOG.warn("Screenshot could not be taken for scenario '{}'", scenario.getName(), e);
            scenario.log("Screenshot could not be taken: " + e.getMessage());
            return null;
        }
    }

    /**
     * The browser page of the current thread, or null when this scenario has none open: a read of
     * the session data that neither starts a browser nor opens a page, so API scenarios stay
     * untouched and a scenario that does open a browser is covered from that step on.
     */
    private static Page currentPage() {
        Object page = SessionDataManager.getInstance().getSessionData("Website");
        if (page instanceof Page && !((Page) page).isClosed()) {
            return (Page) page;
        }
        return null;
    }

    private static ScenarioState state(Scenario scenario) {
        return STATE.computeIfAbsent(scenario.getId(), id -> new ScenarioState());
    }

    /** One scenario's screenshot state, read and written only by that scenario's own thread. */
    private static final class ScenarioState {

        /** The image of the step that is running, until its result says how to label it. */
        private byte[] beforeStep;

        /** Set once the failed step has been dealt with, so only that step counts as the failure. */
        private boolean failureReported;

        private byte[] takeBeforeStep() {
            byte[] held = beforeStep;
            beforeStep = null;
            return held;
        }
    }
}
