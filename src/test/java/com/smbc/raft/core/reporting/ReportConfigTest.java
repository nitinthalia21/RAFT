package com.smbc.raft.core.reporting;

import com.smbc.raft.core.reporting.ScreenshotSettings.Phases;
import com.smbc.raft.core.reporting.ScreenshotSettings.Policy;
import com.smbc.raft.core.reporting.ScreenshotSettings.Trigger;
import org.junit.Test;

import java.nio.file.Path;
import java.util.Map;

import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_STEP;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ReportConfigTest {

    private static final Map<String, String> NO_PROFILE = Map.of();

    private static ReportConfig config(String runnerOptions, Map<String, String> profile) {
        return ReportConfig.fromOptions(runnerOptions, profile::get);
    }

    /** A profile that says nothing about reporting: both reports, Extent after every step. */
    @Test
    public void nothingConfiguredUsesDefaults() {
        ReportConfig config = config(null, NO_PROFILE);

        assertTrue(config.isExtentEnabled());
        assertTrue(config.isMasterthoughtEnabled());
        assertEquals(ScreenshotSettings.DEFAULT, config.getExtentScreenshots());
        assertEquals(ScreenshotSettings.ON_FAILURE, config.getMasterthoughtScreenshots());
        assertEquals(Path.of("target/cucumber-reports/cucumber.json"), config.getJsonFile());
        assertEquals(Path.of("target/cucumber-reports/ExtentReport.html"), config.getExtentFile());
        assertEquals("RAFT Automation Report", config.getReportName());
        assertTrue(config.isApiLogEnabled());
        assertTrue(config.isApiHeaderMasked("authorization"));
        assertFalse(config.isApiHeaderMasked("Content-Type"));
    }

    /** &lt;Extent&gt; present but without the screenshot elements: still ALWAYS + POST. */
    @Test
    public void extentSectionWithoutScreenshotElementsKeepsTheDefault() {
        ReportConfig config = config(null, Map.of("Reporting.Extent.Enabled", "true"));

        assertEquals(ScreenshotSettings.DEFAULT, config.getExtentScreenshots());
        assertTrue(config.isMasterthoughtEnabled());
    }

    @Test
    public void blankValuesFallBackToDefaults() {
        ReportConfig config = config(null, Map.of(
                "Reporting.Extent.ScreenshotPolicy", " ",
                "Reporting.Extent.ScreenshotPhases", ""));

        assertEquals(ScreenshotSettings.DEFAULT, config.getExtentScreenshots());
    }

    @Test
    public void extentIsTheOnlyConfigurableReport() {
        ReportConfig config = config(null, Map.of(
                "Reporting.Name", "Payments Regression",
                "Reporting.Extent.ScreenshotPolicy", "FAILED_SCENARIO",
                "Reporting.Extent.ScreenshotPhases", "PRE_AND_POST",
                "Reporting.Api.MaskHeaders", "X-Secret, X-Other"));

        assertEquals(new ScreenshotSettings(Policy.FAILED_SCENARIO, Phases.PRE_AND_POST), config.getExtentScreenshots());
        // Masterthought keeps the screenshot of the failed step whatever Extent is set to
        assertEquals(ScreenshotSettings.ON_FAILURE, config.getMasterthoughtScreenshots());
        assertEquals("Payments Regression", config.getReportName());
        // File names are fixed, so e-mail attachments and CI globs can rely on them
        assertEquals(Path.of("target/cucumber-reports/cucumber.json"), config.getJsonFile());
        assertEquals(Path.of("target/cucumber-reports/ExtentReport.html"), config.getExtentFile());
        assertTrue(config.isApiHeaderMasked("x-secret"));
        assertFalse(config.isApiHeaderMasked("Authorization"));
    }

    /** &lt;Extent&gt;&lt;Enabled&gt;false: Extent off, Masterthought still on. */
    @Test
    public void disablingExtentLeavesMasterthoughtOn() {
        ReportConfig config = config(null, Map.of("Reporting.Extent.Enabled", "false"));

        assertFalse(config.isExtentEnabled());
        assertTrue(config.isMasterthoughtEnabled());
        assertEquals(ScreenshotSettings.OFF, config.getExtentScreenshots());
        assertTrue(config.captures(AFTER_FAILED_STEP));
        assertFalse(config.captures(AFTER_STEP));
    }

    @Test
    public void valuesAreNotCaseSensitive() {
        ReportConfig config = config(null, Map.of(
                "Reporting.Extent.Enabled", "TRUE",
                "Reporting.Extent.ScreenshotPolicy", "failed_scenario",
                "Reporting.Extent.ScreenshotPhases", "Pre_And_Post"));

        assertTrue(config.isExtentEnabled());
        assertEquals(new ScreenshotSettings(Policy.FAILED_SCENARIO, Phases.PRE_AND_POST), config.getExtentScreenshots());
        assertEquals(Phases.PRE_AND_POST,
                config(null, Map.of("Reporting.Extent.ScreenshotPhases", "pre and post")).getExtentScreenshots().phases());
    }

    @Test
    public void runnerTypeReplacesBothEnabledElements() {
        Map<String, String> profile = Map.of("Reporting.Extent.Enabled", "false", "Reporting.Masterthought.Enabled", "true");

        ReportConfig extentOnly = config("type=EXTENT", profile);
        assertTrue(extentOnly.isExtentEnabled());
        assertFalse(extentOnly.isMasterthoughtEnabled());

        ReportConfig none = config("type=NONE", profile);
        assertFalse(none.isExtentEnabled() || none.isMasterthoughtEnabled());
        assertTrue(none.capturesNothing());

        ReportConfig fromProfile = config(null, profile);
        assertFalse(fromProfile.isExtentEnabled());
        assertTrue(fromProfile.isMasterthoughtEnabled());
    }

    @Test
    public void runnerOptionWinsOverProfile() {
        ReportConfig config = config("extent.screenshotPolicy=NEVER",
                Map.of("Reporting.Extent.ScreenshotPolicy", "ALWAYS"));

        assertEquals(Policy.NEVER, config.getExtentScreenshots().policy());
    }

    /** One screenshot serves both reports: it is taken when either of them shows it. */
    @Test
    public void screenshotsAreTakenOnceForWhateverAnyEnabledReportShows() {
        ReportConfig alwaysPre = config(null, Map.of(
                "Reporting.Extent.ScreenshotPolicy", "ALWAYS",
                "Reporting.Extent.ScreenshotPhases", "PRE"));
        assertTrue(alwaysPre.captures(BEFORE_STEP));
        assertTrue(alwaysPre.captures(BEFORE_FAILED_STEP));
        assertTrue(alwaysPre.capturesBeforeStep());
        assertFalse(alwaysPre.captures(AFTER_STEP));
        // Masterthought still needs the failed step's own screenshot
        assertTrue(alwaysPre.captures(AFTER_FAILED_STEP));

        ReportConfig extentNever = config(null, Map.of("Reporting.Extent.ScreenshotPolicy", "NEVER"));
        assertFalse(extentNever.capturesBeforeStep());
        assertEquals(1, captured(extentNever));
        assertTrue(extentNever.captures(AFTER_FAILED_STEP));

        ReportConfig nothingAtAll = config("type=NONE", Map.of("Reporting.Extent.ScreenshotPolicy", "ALWAYS"));
        assertTrue(nothingAtAll.capturesNothing());
        assertFalse(nothingAtAll.capturesBeforeStep());
    }

    @Test
    public void profileElementNames() {
        assertEquals("Reporting.Extent.Enabled", ReportConfig.profileKey("extent.enabled"));
        assertEquals("Reporting.Extent.ScreenshotPolicy", ReportConfig.profileKey("extent.screenshotPolicy"));
        assertEquals("Reporting.Extent.ScreenshotPhases", ReportConfig.profileKey("extent.screenshotPhases"));
        assertEquals("Reporting.OutputDir", ReportConfig.profileKey("outputDir"));
    }

    @Test
    public void pluginKeepsTheSettingsOfTheRunningSuite() {
        ReportConfig before = ReportConfig.get();
        try {
            ReportConfig.use(config("type=NONE", NO_PROFILE));
            assertFalse(ReportConfig.get().isExtentEnabled());
        } finally {
            ReportConfig.use(before);
        }
    }

    @Test
    public void parallelJvmsGetTheirOwnReportFolder() {
        String property = "surefire.forkNumber";
        String before = System.getProperty(property);
        try {
            System.setProperty(property, "3");
            assertEquals(Path.of("target/cucumber-reports-fork3/ExtentReport.html"), config(null, NO_PROFILE).getExtentFile());
            System.setProperty(property, "1");
            assertEquals(Path.of("target/cucumber-reports/ExtentReport.html"), config(null, NO_PROFILE).getExtentFile());
        } finally {
            if (before == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, before);
            }
        }
    }

    /** A missing setting is fine; a wrong one stops the run, naming the element and its values. */
    @Test
    public void wrongValuesFailNamingTheSettingAndWhatIsAccepted() {
        assertMessageContains("(profile Reporting.Extent.ScreenshotPolicy) 'true' - expected one of "
                        + "[NEVER, FAILED_SCENARIO, ALWAYS]",
                () -> config(null, Map.of("Reporting.Extent.ScreenshotPolicy", "true")));
        assertMessageContains("(profile Reporting.Extent.ScreenshotPhases) 'BOTH' - expected one of "
                        + "[PRE, POST, PRE_AND_POST]",
                () -> config(null, Map.of("Reporting.Extent.ScreenshotPhases", "BOTH")));
        assertMessageContains("(profile Reporting.Extent.Enabled) 'yes' - expected true or false",
                () -> config(null, Map.of("Reporting.Extent.Enabled", "yes")));
        // Options dropped as not worth configuring are rejected, rather than silently ignored
        assertMessageContains("Unknown RaftReportPlugin option 'extent.theme'", () -> config("extent.theme=DARK", NO_PROFILE));
        assertMessageContains("Unknown RaftReportPlugin option 'api.maxBodyChars'", () -> config("api.maxBodyChars=50", NO_PROFILE));
        assertMessageContains("runner option type", () -> config("type=EXTENTE", NO_PROFILE));
        // Masterthought screenshots are not configurable
        assertMessageContains("Unknown RaftReportPlugin option 'masterthought.screenshotPolicy'",
                () -> config("masterthought.screenshotPolicy=NEVER", NO_PROFILE));
        assertMessageContains("Unknown RaftReportPlugin option 'masterthought.buildNumber'",
                () -> config("masterthought.buildNumber=42", NO_PROFILE));
        assertMessageContains("Unknown RaftReportPlugin option 'reportType'", () -> config("reportType=EXTENT", NO_PROFILE));
        assertMessageContains("expected name=value", () -> config("EXTENT", NO_PROFILE));
    }

    /** How many of the four triggers this configuration takes a screenshot for. */
    private static int captured(ReportConfig config) {
        int matching = 0;
        for (Trigger trigger : Trigger.values()) {
            if (config.captures(trigger)) {
                matching++;
            }
        }
        return matching;
    }

    private static void assertMessageContains(String expected, org.junit.function.ThrowingRunnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action);
        assertTrue(e.getMessage(), e.getMessage().contains(expected));
    }
}
