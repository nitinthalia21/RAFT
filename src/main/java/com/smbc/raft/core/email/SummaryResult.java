package com.smbc.raft.core.email;

import java.util.List;

/**
 * Scenario counts for one execution, used to build the report email.
 */
public class SummaryResult {

    private final int totalScenarios;
    private final int passedScenarios;
    private final int failedScenarios;
    private final int skippedScenarios;

    private final List<String> failedScenarioNames;

    public SummaryResult(
            int totalScenarios,
            int passedScenarios,
            int failedScenarios,
            int skippedScenarios,
            List<String> failedScenarioNames) {

        if (totalScenarios < 0 || passedScenarios < 0 || failedScenarios < 0 || skippedScenarios < 0) {
            throw new IllegalArgumentException("Execution counts cannot be negative");
        }
        if ((long) passedScenarios + failedScenarios + skippedScenarios != totalScenarios) {
            throw new IllegalArgumentException("Total must equal passed + failed + skipped");
        }
        this.totalScenarios = totalScenarios;
        this.passedScenarios = passedScenarios;
        this.failedScenarios = failedScenarios;
        this.skippedScenarios = skippedScenarios;
        this.failedScenarioNames = List.copyOf(failedScenarioNames);
    }

    public int getTotalTests() { return totalScenarios; }

    public int getPassedTests() { return passedScenarios; }

    public int getFailedTests() { return failedScenarios; }

    public int getSkippedTests() { return skippedScenarios; }

    public List<String> getFailedTestNames() { return failedScenarioNames; }

    public int getTotalScenarios() { return totalScenarios; }

    public int getPassedScenarios() { return passedScenarios; }

    public int getFailedScenarios() { return failedScenarios; }

    public int getSkippedScenarios() { return skippedScenarios; }

    public List<String> getFailedScenarioNames() { return failedScenarioNames; }
}
