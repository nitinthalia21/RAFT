package com.smbc.raft.core.reporting;

import java.util.Arrays;
import java.util.Optional;

/**
 * The whole screenshot model in one place: what a report can be told to show ({@link Policy} and
 * {@link Phases}, i.e. {@code <ScreenshotPolicy>} and {@code <ScreenshotPhases>}), what a screenshot
 * can be taken for ({@link Trigger}), and the table that ties the two together:
 * <pre>
 * ScreenshotPolicy  | PRE                      | POST                    | PRE_AND_POST
 * ------------------+--------------------------+-------------------------+-----------------------------------
 * NEVER             | none                     | none                    | none
 * FAILED_SCENARIO   | before the failed step   | after the failed step   | before and after the failed step
 * ALWAYS            | before every step        | after every step        | before and after every step
 * </pre>
 * {@link #shows(Trigger)} is the single place that table is implemented: the capture logic, the
 * Extent report and the Masterthought report all read it, so they can never disagree. Only the
 * Extent report is configurable ({@code <Reporting><Extent>}); Masterthought is fixed to
 * {@link #ON_FAILURE}.
 */
public record ScreenshotSettings(Policy policy, Phases phases) {

    /** {@code <ScreenshotPolicy>}: when a screenshot is taken. */
    public enum Policy {NEVER, FAILED_SCENARIO, ALWAYS}

    /** {@code <ScreenshotPhases>}: where around a step it is taken. */
    public enum Phases {
        PRE, POST, PRE_AND_POST;

        private boolean covers(Trigger trigger) {
            return trigger.preStep() ? this != POST : this != PRE;
        }
    }

    /**
     * Why a screenshot was taken: before or after a step, and whether that step is the one the
     * scenario failed on. A screenshot is taken once and attached to the scenario under
     * {@link #label()}, which is how each report recognises it and applies its own settings.
     */
    public enum Trigger {

        BEFORE_STEP(true, false, "Screenshot - before step"),
        AFTER_STEP(false, false, "Screenshot - after step"),
        BEFORE_FAILED_STEP(true, true, "Screenshot - before failed step"),
        AFTER_FAILED_STEP(false, true, "Screenshot - failed step");

        private final boolean preStep;
        private final boolean failedStep;
        private final String label;

        Trigger(boolean preStep, boolean failedStep, String label) {
            this.preStep = preStep;
            this.failedStep = failedStep;
            this.label = label;
        }

        /** True when the screenshot is taken before the step runs, false when after. */
        public boolean preStep() {
            return preStep;
        }

        /** True when the step is the one the scenario failed on. */
        public boolean failedStep() {
            return failedStep;
        }

        /** The attachment name the screenshot is stored under. */
        public String label() {
            return label;
        }

        public static Trigger of(boolean preStep, boolean failedStep) {
            if (preStep) {
                return failedStep ? BEFORE_FAILED_STEP : BEFORE_STEP;
            }
            return failedStep ? AFTER_FAILED_STEP : AFTER_STEP;
        }

        /** The trigger whose label is {@code attachmentName}; empty for any other attachment. */
        public static Optional<Trigger> fromLabel(String attachmentName) {
            return Arrays.stream(values()).filter(trigger -> trigger.label.equals(attachmentName)).findFirst();
        }
    }

    /** What Extent does when the profile says nothing: a screenshot after every step. */
    public static final ScreenshotSettings DEFAULT = new ScreenshotSettings(Policy.ALWAYS, Phases.POST);

    /** What Masterthought always does: only the screenshot of the step the scenario failed on. */
    public static final ScreenshotSettings ON_FAILURE = new ScreenshotSettings(Policy.FAILED_SCENARIO, Phases.POST);

    /** What a disabled report wants: nothing. */
    public static final ScreenshotSettings OFF = new ScreenshotSettings(Policy.NEVER, Phases.POST);

    /** Whether this report shows a screenshot taken for {@code trigger}. */
    public boolean shows(Trigger trigger) {
        return switch (policy) {
            case NEVER -> false;
            case FAILED_SCENARIO -> trigger.failedStep() && phases.covers(trigger);
            case ALWAYS -> phases.covers(trigger);
        };
    }
}
