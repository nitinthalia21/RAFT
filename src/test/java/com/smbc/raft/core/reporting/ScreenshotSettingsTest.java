package com.smbc.raft.core.reporting;

import com.smbc.raft.core.reporting.ScreenshotSettings.Phases;
import com.smbc.raft.core.reporting.ScreenshotSettings.Policy;
import com.smbc.raft.core.reporting.ScreenshotSettings.Trigger;
import org.junit.Test;

import java.util.EnumSet;
import java.util.Set;

import static com.smbc.raft.core.reporting.ScreenshotSettings.Phases.POST;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Phases.PRE;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Phases.PRE_AND_POST;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Policy.ALWAYS;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Policy.FAILED_SCENARIO;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Policy.NEVER;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.AFTER_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_FAILED_STEP;
import static com.smbc.raft.core.reporting.ScreenshotSettings.Trigger.BEFORE_STEP;
import static org.junit.Assert.assertEquals;

/** The ScreenshotPolicy x ScreenshotPhases table, exactly as documented, one case per cell. */
public class ScreenshotSettingsTest {

    @Test
    public void neverShowsNothingWhateverThePhasesAre() {
        for (Phases phases : Phases.values()) {
            assertEquals(phases.name(), Set.of(), shown(NEVER, phases));
        }
    }

    @Test
    public void failedScenarioShowsOnlyTheStepTheScenarioFailedOn() {
        assertEquals(Set.of(BEFORE_FAILED_STEP), shown(FAILED_SCENARIO, PRE));
        assertEquals(Set.of(AFTER_FAILED_STEP), shown(FAILED_SCENARIO, POST));
        assertEquals(Set.of(BEFORE_FAILED_STEP, AFTER_FAILED_STEP), shown(FAILED_SCENARIO, PRE_AND_POST));
    }

    @Test
    public void alwaysShowsEveryStep() {
        assertEquals(Set.of(BEFORE_STEP, BEFORE_FAILED_STEP), shown(ALWAYS, PRE));
        assertEquals(Set.of(AFTER_STEP, AFTER_FAILED_STEP), shown(ALWAYS, POST));
        assertEquals(Set.of(BEFORE_STEP, BEFORE_FAILED_STEP, AFTER_STEP, AFTER_FAILED_STEP), shown(ALWAYS, PRE_AND_POST));
    }

    /** The named settings the framework itself uses. */
    @Test
    public void defaults() {
        assertEquals(shown(ALWAYS, POST), shown(ScreenshotSettings.DEFAULT));
        assertEquals(shown(FAILED_SCENARIO, POST), shown(ScreenshotSettings.ON_FAILURE));
        assertEquals(Set.of(), shown(ScreenshotSettings.OFF));
    }

    private static Set<Trigger> shown(Policy policy, Phases phases) {
        return shown(new ScreenshotSettings(policy, phases));
    }

    private static Set<Trigger> shown(ScreenshotSettings settings) {
        Set<Trigger> shown = EnumSet.noneOf(Trigger.class);
        for (Trigger trigger : Trigger.values()) {
            if (settings.shows(trigger)) {
                shown.add(trigger);
            }
        }
        return shown;
    }
}
