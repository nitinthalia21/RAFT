package com.smbc.raft.core.reporting.context;

import io.cucumber.java.Scenario;

/**
 * The scenario running on the current thread. Cucumber runs each scenario, with all its hooks
 * and steps, on one thread, so a ThreadLocal is correct for parallel execution. It is cleared
 * when the scenario ends so a pooled thread never sees the previous scenario.
 */
public final class ScenarioContext {

    private static final ThreadLocal<Scenario> CURRENT = new ThreadLocal<>();

    private ScenarioContext() {
    }

    public static void set(Scenario scenario) {
        CURRENT.set(scenario);
    }

    /** The running scenario, or null outside a scenario (e.g. in a unit test). */
    public static Scenario get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
