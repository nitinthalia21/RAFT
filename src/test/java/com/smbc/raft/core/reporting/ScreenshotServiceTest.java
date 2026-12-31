package com.smbc.raft.core.reporting;

import com.smbc.raft.core.reporting.ScreenshotSettings.Trigger;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_STEP;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * A scenario of four steps whose third one fails, as Cucumber reports it: the scenario counts as
 * failed from that step on and the fourth step is skipped.
 */
public class ScreenshotServiceTest {

    private static final List<Boolean> PASSES = List.of(false, false, false, false);
    private static final List<Boolean> FAILS_ON_THIRD = List.of(false, false, true, true);

    @Test
    public void extentDefaultTakesOneScreenshotAfterEveryStep() {
        ReportConfig config = config(Map.of());   // nothing in the profile: ALWAYS + POST

        assertEquals(List.of(List.of(AFTER_STEP), List.of(AFTER_STEP), List.of(AFTER_STEP), List.of(AFTER_STEP)),
                run(config, PASSES));
        assertEquals(List.of(List.of(AFTER_STEP), List.of(AFTER_STEP), List.of(AFTER_FAILED_STEP), List.of()),
                run(config, FAILS_ON_THIRD));
    }

    @Test
    public void failedScenarioTakesNothingUntilAStepFails() {
        ReportConfig config = config(Map.of(
                "Reporting.Extent.ScreenshotPolicy", "FAILED_SCENARIO",
                "Reporting.Extent.ScreenshotPhases", "PRE_AND_POST"));

        assertEquals(List.of(List.of(), List.of(), List.of(), List.of()), run(config, PASSES));
        assertEquals(List.of(List.of(), List.of(), List.of(BEFORE_FAILED_STEP, AFTER_FAILED_STEP), List.of()),
                run(config, FAILS_ON_THIRD));
        // The image of a step that has not run yet has to be taken in advance to exist at all
        assertTrue(config.capturesBeforeStep());
    }

    @Test
    public void alwaysPreTakesTheImageBeforeEveryStep() {
        ReportConfig config = config(Map.of(
                "Reporting.Extent.ScreenshotPolicy", "ALWAYS",
                "Reporting.Extent.ScreenshotPhases", "PRE"));

        // The failed step's after-image is still taken, because Masterthought shows it
        assertEquals(List.of(List.of(BEFORE_STEP), List.of(BEFORE_STEP),
                        List.of(BEFORE_FAILED_STEP, AFTER_FAILED_STEP), List.of()),
                run(config, FAILS_ON_THIRD));
    }

    @Test
    public void extentOffStillLeavesMasterthoughtTheFailedStep() {
        ReportConfig config = config(Map.of("Reporting.Extent.Enabled", "false"));

        assertEquals(List.of(List.of(), List.of(), List.of(AFTER_FAILED_STEP), List.of()), run(config, FAILS_ON_THIRD));
        assertFalse(config.capturesBeforeStep());
    }

    @Test
    public void noReportAtAllTakesNoScreenshot() {
        ReportConfig config = ReportConfig.fromOptions("type=NONE", key -> null);

        assertTrue(config.capturesNothing());
        assertEquals(List.of(List.of(), List.of(), List.of(), List.of()), run(config, FAILS_ON_THIRD));
    }

    private static ReportConfig config(Map<String, String> profile) {
        return ReportConfig.fromOptions(null, profile::get);
    }

    /** What each step of a scenario attaches, given whether the scenario has failed by then. */
    private static List<List<Trigger>> run(ReportConfig config, List<Boolean> scenarioFailedAfterStep) {
        List<List<Trigger>> perStep = new ArrayList<>();
        boolean failureReported = false;
        for (boolean scenarioFailed : scenarioFailedAfterStep) {
            perStep.add(ScreenshotService.triggers(config, scenarioFailed, failureReported));
            failureReported |= scenarioFailed;
        }
        return perStep;
    }
}
