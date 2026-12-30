package com.smbc.raft.core.reporting.config;

import com.smbc.raft.core.reporting.screenshot.ScreenshotTrigger;
import org.junit.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ReportConfigTest {

    private static final Map<String, String> NO_PROFILE = Map.of();

    private static ReportConfig config(String runnerOptions, Map<String, String> profile) {
        return ReportConfig.fromOptions(runnerOptions, profile::get);
    }

    @Test
    public void nothingConfiguredUsesDefaults() {
        ReportConfig config = config(null, NO_PROFILE);

        assertTrue(config.isExtentEnabled());
        assertTrue(config.isMasterthoughtEnabled());
        assertEquals(new ScreenshotSettings(true, true), config.getExtentScreenshots());
        assertEquals(new ScreenshotSettings(true, false), config.getMasterthoughtScreenshots());
        assertEquals(Path.of("target/cucumber-reports/cucumber.json"), config.getJsonFile());
        assertEquals(Path.of("target/cucumber-reports/ExtentReport.html"), config.getExtentFile());
        assertEquals("RAFT Automation Report", config.getExtentDocumentTitle());
        assertTrue(config.isApiLogEnabled());
        assertTrue(config.isApiHeaderMasked("authorization"));
        assertFalse(config.isApiHeaderMasked("Content-Type"));
    }

    @Test
    public void reportingSectionsOfTheProfile() {
        ReportConfig config = config(null, Map.of(
                "Reporting.Name", "Payments Regression",
                "Reporting.Extent.Enabled", "true",
                "Reporting.Extent.ScreenshotPolicy", "true",
                "Reporting.Extent.ScreenshotPhases", "false",
                "Reporting.Extent.Theme", "dark",
                "Reporting.Masterthought.Enabled", "false",
                "Reporting.Masterthought.ScreenshotPolicy", "False",
                "Reporting.Masterthought.ScreenshotPhases", "True",
                "Reporting.Api.MaskHeaders", "X-Secret, X-Other"));

        assertTrue(config.isExtentEnabled());
        assertFalse(config.isMasterthoughtEnabled());
        assertEquals(new ScreenshotSettings(true, false), config.getExtentScreenshots());
        assertEquals(new ScreenshotSettings(false, true), config.getMasterthoughtScreenshots());
        assertEquals("Payments Regression", config.getExtentDocumentTitle());
        assertEquals("DARK", config.getExtentTheme());
        assertTrue(config.isApiHeaderMasked("x-secret"));
        assertFalse(config.isApiHeaderMasked("Authorization"));
    }

    @Test
    public void runnerTypeReplacesBothEnabledElements() {
        Map<String, String> profile = Map.of("Reporting.Extent.Enabled", "false", "Reporting.Masterthought.Enabled", "true");

        ReportConfig extentOnly = config("type=EXTENT", profile);
        assertTrue(extentOnly.isExtentEnabled());
        assertFalse(extentOnly.isMasterthoughtEnabled());

        ReportConfig none = config("type=NONE", profile);
        assertFalse(none.isExtentEnabled() || none.isMasterthoughtEnabled());

        ReportConfig fromProfile = config(null, profile);
        assertFalse(fromProfile.isExtentEnabled());
        assertTrue(fromProfile.isMasterthoughtEnabled());
    }

    @Test
    public void runnerOptionWinsOverProfile() {
        ReportConfig config = config("extent.screenshotPhases=false",
                Map.of("Reporting.Extent.ScreenshotPhases", "true"));

        assertFalse(config.getExtentScreenshots().preAndPost());
    }

    @Test
    public void screenshotsAreTakenOnlyForEnabledReportsThatWantThem() {
        Map<String, String> profile = Map.of(
                "Reporting.Extent.ScreenshotPolicy", "false",
                "Reporting.Extent.ScreenshotPhases", "true",
                "Reporting.Masterthought.ScreenshotPolicy", "true",
                "Reporting.Masterthought.ScreenshotPhases", "false");

        ReportConfig both = config(null, profile);
        assertTrue(both.capturePreAndPost() && both.captureFailedScenario());

        ReportConfig masterthoughtOnly = config("type=MASTERTHOUGHT", profile);
        assertFalse(masterthoughtOnly.capturePreAndPost());
        assertTrue(masterthoughtOnly.captureFailedScenario());

        ReportConfig none = config("type=NONE", profile);
        assertFalse(none.capturePreAndPost() || none.captureFailedScenario());

        ReportConfig allFalse = config(null, Map.of(
                "Reporting.Extent.ScreenshotPolicy", "false", "Reporting.Extent.ScreenshotPhases", "false",
                "Reporting.Masterthought.ScreenshotPolicy", "false", "Reporting.Masterthought.ScreenshotPhases", "false"));
        assertFalse(allFalse.capturePreAndPost() || allFalse.captureFailedScenario());
    }

    @Test
    public void whatEachReportShows() {
        ScreenshotSettings failedOnly = new ScreenshotSettings(true, false);
        assertTrue(failedOnly.shows(ScreenshotTrigger.FAILED_STEP));
        assertFalse(failedOnly.shows(ScreenshotTrigger.PRE_STEP) || failedOnly.shows(ScreenshotTrigger.POST_STEP));

        // The failed-step screenshot is also the after-step image of the failed step
        ScreenshotSettings preAndPost = new ScreenshotSettings(false, true);
        for (ScreenshotTrigger trigger : ScreenshotTrigger.values()) {
            assertTrue(preAndPost.shows(trigger));
        }

        ScreenshotSettings nothing = new ScreenshotSettings(false, false);
        for (ScreenshotTrigger trigger : ScreenshotTrigger.values()) {
            assertFalse(nothing.shows(trigger));
        }
    }

    @Test
    public void profileElementNames() {
        assertEquals("Reporting.Extent.Enabled", ReportConfig.profileKey("extent.enabled"));
        assertEquals("Reporting.Extent.ScreenshotPolicy", ReportConfig.profileKey("extent.screenshotPolicy"));
        assertEquals("Reporting.Masterthought.ScreenshotPhases", ReportConfig.profileKey("masterthought.screenshotPhases"));
        assertEquals("Reporting.OutputDir", ReportConfig.profileKey("outputDir"));
    }

    @Test
    public void blankValuesFallBackToDefaults() {
        assertTrue(config(null, Map.of("Reporting.Extent.ScreenshotPhases", " ")).getExtentScreenshots().preAndPost());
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
    public void mistakesFailNamingTheSetting() {
        assertMessageContains("runner option type", () -> config("type=EXTENTE", NO_PROFILE));
        assertMessageContains("(profile Reporting.Extent.ScreenshotPhases) 'POST' - expected true or false",
                () -> config(null, Map.of("Reporting.Extent.ScreenshotPhases", "POST")));
        assertMessageContains("(profile Reporting.Masterthought.ScreenshotPolicy) 'FAILED_SCENARIO' - expected true or false",
                () -> config(null, Map.of("Reporting.Masterthought.ScreenshotPolicy", "FAILED_SCENARIO")));
        assertMessageContains("(profile Reporting.Masterthought.Enabled)",
                () -> config(null, Map.of("Reporting.Masterthought.Enabled", "yes")));
        assertMessageContains("(profile Reporting.Extent.Theme)", () -> config(null, Map.of("Reporting.Extent.Theme", "BLUE")));
        assertMessageContains("Unknown RaftReportPlugin option 'reportType'", () -> config("reportType=EXTENT", NO_PROFILE));
        assertMessageContains("expected name=value", () -> config("EXTENT", NO_PROFILE));
    }

    private static void assertMessageContains(String expected, org.junit.function.ThrowingRunnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action);
        assertTrue(e.getMessage(), e.getMessage().contains(expected));
    }
}
