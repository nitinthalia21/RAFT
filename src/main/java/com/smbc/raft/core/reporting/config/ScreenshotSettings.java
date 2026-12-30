package com.smbc.raft.core.reporting.config;

import com.smbc.raft.core.reporting.screenshot.ScreenshotTrigger;

/**
 * The screenshots one report wants, from its section in {@code <Reporting>}:
 * <ul>
 *     <li>{@code <ScreenshotPolicy>true</ScreenshotPolicy>}: a screenshot of the step where the
 *     scenario failed ({@link #failedScenario()}).</li>
 *     <li>{@code <ScreenshotPhases>true</ScreenshotPhases>}: a screenshot before and after every
 *     step ({@link #preAndPost()}).</li>
 * </ul>
 * Both false means no screenshots in that report.
 */
public record ScreenshotSettings(boolean failedScenario, boolean preAndPost) {

    /** Whether this report shows a screenshot taken for {@code trigger}. */
    public boolean shows(ScreenshotTrigger trigger) {
        return switch (trigger) {
            case PRE_STEP, POST_STEP -> preAndPost;
            // The failed-step screenshot is also the after-step image of the step that failed
            case FAILED_STEP -> failedScenario || preAndPost;
        };
    }

    public boolean showsAll() {
        return preAndPost;
    }
}
