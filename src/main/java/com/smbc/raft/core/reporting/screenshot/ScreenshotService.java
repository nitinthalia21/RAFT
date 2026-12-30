package com.smbc.raft.core.reporting.screenshot;

import com.microsoft.playwright.Page;
import com.smbc.raft.core.reporting.config.ReportConfig;
import com.smbc.raft.core.session.SessionDataManager;
import io.cucumber.java.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Takes the screenshots the enabled reports ask for with {@code <ScreenshotPolicy>} (failed
 * scenario) and {@code <ScreenshotPhases>} (before and after every step), for every scenario, with
 * no tag needed. Scenarios without an open browser page (API, DB, file tests) are skipped
 * automatically. Steps skipped after a failure get no screenshots. A screenshot problem is logged
 * and noted on the step; it never fails the test. State is kept per scenario id, so parallel
 * scenarios do not interfere.
 */
public final class ScreenshotService {

    private static final Logger LOG = LoggerFactory.getLogger(ScreenshotService.class);

    // Scenarios whose failing step has been handled, so the failure is captured only once
    private static final Set<String> failureHandled = ConcurrentHashMap.newKeySet();

    private ScreenshotService() {
    }

    /** Called from {@code @BeforeStep}. */
    public static void beforeStep(Scenario scenario) {
        if (!scenario.isFailed() && ReportConfig.get().capturePreAndPost()) {
            capture(scenario, ScreenshotTrigger.PRE_STEP);
        }
    }

    /**
     * Called from {@code @AfterStep}. The step where the scenario failed gets one FAILED_STEP
     * screenshot (which reports with ScreenshotPhases true also show as its after-step image).
     */
    public static void afterStep(Scenario scenario) {
        ReportConfig config = ReportConfig.get();
        boolean firstFailure = scenario.isFailed() && failureHandled.add(scenario.getId());
        if (firstFailure) {
            if (config.captureFailedScenario() || config.capturePreAndPost()) {
                capture(scenario, ScreenshotTrigger.FAILED_STEP);
            }
        } else if (!scenario.isFailed() && config.capturePreAndPost()) {
            capture(scenario, ScreenshotTrigger.POST_STEP);
        }
    }

    /** Called from {@code @After}. */
    public static void scenarioFinished(Scenario scenario) {
        failureHandled.remove(scenario.getId());
    }

    private static void capture(Scenario scenario, ScreenshotTrigger trigger) {
        Page page = currentPage();
        if (page == null) {
            return;
        }
        try {
            scenario.attach(page.screenshot(), "image/png", trigger.label());
        } catch (RuntimeException e) {
            LOG.warn("{} could not be taken for scenario '{}'", trigger.label(), scenario.getName(), e);
            scenario.log(trigger.label() + " could not be taken: " + e.getMessage());
        }
    }

    /** The browser page of the current thread, or null when this scenario has none open. */
    private static Page currentPage() {
        Object page = SessionDataManager.getInstance().getSessionData("Website");
        if (page instanceof Page && !((Page) page).isClosed()) {
            return (Page) page;
        }
        return null;
    }
}
