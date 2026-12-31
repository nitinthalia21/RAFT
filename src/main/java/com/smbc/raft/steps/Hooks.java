package com.smbc.raft.steps;

import com.smbc.raft.core.data.TestDataManager;
import com.smbc.raft.core.reporting.RaftReport;
import com.smbc.raft.core.reporting.ReportConfig;
import com.smbc.raft.core.reporting.ScreenshotService;
import io.cucumber.java.*;

public class Hooks {

    /** The scenario running on the current thread; null outside a scenario. */
    public static Scenario getScenario() { return RaftReport.currentScenario(); }

    @BeforeAll
    public static void setup() {
        // Reads <Reporting>, so a wrong value stops the run before the first scenario even when the
        // runner does not register RaftReportPlugin. A profile without <Reporting> is fine: defaults.
        ReportConfig.get();
        TestDataManager testDataManager = TestDataManager.getInstance();
        testDataManager.testEnvSetup();
    }

    // order 0 runs before any project @Before hook, so they can already use getScenario()
    @Before(order = 0)
    public void beforeScenario(Scenario scenario) {
        RaftReport.beginScenario(scenario);
        String fullFeaturePath = scenario.getUri().toString();
        String featurePath = fullFeaturePath.split("features/")[1].replace(".feature", "");
        TestDataManager testDataManager = TestDataManager.getInstance();
        testDataManager.testEnvSetup();
        testDataManager.featureSetup(featurePath);
    }

    @After
    public void afterScenario() {
        TestDataManager testDataManager = TestDataManager.getInstance();
        testDataManager.saveTestData();
    }

    // order 0 runs after every other @After hook, so they can still use getScenario()
    @After(order = 0)
    public void clearScenario(Scenario scenario) {
        ScreenshotService.scenarioFinished(scenario);
        RaftReport.endScenario();
    }

    /** Screenshots for every scenario with an open browser, no tag needed: see ScreenshotPolicy / ScreenshotPhases under &lt;Reporting&gt;. */
    @BeforeStep
    public void beforeStep(Scenario scenario) {
        ScreenshotService.beforeStep(scenario);
    }

    @AfterStep
    public void afterStep(Scenario scenario) {
        ScreenshotService.afterStep(scenario);
    }
}
