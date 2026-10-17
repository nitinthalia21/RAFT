package com.smbc.raft.steps;

import com.smbc.raft.core.config.ProfileConfig;
import com.smbc.raft.core.data.TestDataManager;
import com.smbc.raft.core.web.WebPage;
import com.smbc.raft.core.xray.XrayCloudClient;
import io.cucumber.java.*;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Hooks {

    private static Map<Integer, Scenario> scenarios = new ConcurrentHashMap<>();

    public static Scenario getScenario() { return scenarios.get((int) Thread.currentThread().getId()); }


    private static void setScenario(Scenario scenario) {
        int threadID = (int) Thread.currentThread().getId();
        scenarios.put(threadID, scenario);
    }

    @BeforeAll
    public static void setup() {
        TestDataManager testDataManager = TestDataManager.getInstance();
        testDataManager.testEnvSetup();
    }

    @Before
    public void beforeScenario(Scenario scenario) {
        setScenario(scenario);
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

    @AfterStep("@UI")
    public void afterUIStep() {
        WebPage page = new WebPage();
        byte[] screenShotData = page.getScreenshot();
        if(screenShotData != null) {
            getScenario().attach(page.getScreenshot(), "img/png", "screenshot");
        }
    }

    @AfterAll
    public static void publishResultsToXray() {
        String configuredPath = ProfileConfig.getInstance().getProperty("Cucumber.JsonReportPath");
        Path reportPath = Path.of(configuredPath != null && !configuredPath.isBlank()
                ? configuredPath : "target/cucumber-report/cucumber.json");
        new XrayCloudClient().publish(reportPath);
    }
}
