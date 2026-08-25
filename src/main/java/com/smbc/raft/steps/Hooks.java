package com.smbc.raft.steps;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;

/**
 * Cucumber @Before / @After hooks for scenario setup and teardown.
 * <p>
 * Also exposes the current {@link Scenario} via a thread-local so that non-step-definition
 * classes (e.g. helpers under {@code core}) can attach log output to the running scenario.
 */
public class Hooks {

    private static final ThreadLocal<Scenario> CURRENT_SCENARIO = new ThreadLocal<>();

    @Before
    public void beforeScenario(Scenario scenario) {
        CURRENT_SCENARIO.set(scenario);
        // TODO: additional setup (browser start, DB connections, etc.)
    }

    @After
    public void afterScenario(Scenario scenario) {
        // TODO: additional teardown (browser stop, DB disconnects, etc.)
        CURRENT_SCENARIO.remove();
    }

    /**
     * @return the Cucumber {@link Scenario} currently executing on this thread.
     */
    public static Scenario getScenario() {
        return CURRENT_SCENARIO.get();
    }
}
