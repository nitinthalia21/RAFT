package com.smbc.raft.core.email;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Adapter for traditional Cucumber JSON. Other frameworks may construct SummaryResult directly.
 */
public class ResultSummarizer {

    private ResultSummarizer() {
    }

    public static SummaryResult parseReport(String reportPath) {
        if (reportPath == null || reportPath.isBlank()) {
            throw new IllegalArgumentException("Cucumber report path cannot be blank");
        }
        try {
            return parseReport(Path.of(reportPath));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read Cucumber report: " + reportPath, exception);
        }
    }

    public static SummaryResult parseReport(Path report) throws IOException {
        Objects.requireNonNull(report, "report");
        JsonNode features = new ObjectMapper().readTree(report.toFile());
        requireArray(features, "Cucumber report");
        int total = 0;
        int passed = 0;
        int failed = 0;
        int skipped = 0;
        List<String> failedNames = new ArrayList<>();

        for (JsonNode feature : features) {
            JsonNode elements = feature.get("elements");
            requireArray(elements, "Feature elements");
            Outcome background = Outcome.PASSED;
            for (JsonNode element : elements) {
                String type = element.path("type").asText();
                if ("background".equals(type)) {
                    // Legacy JSON emits a background separately for each scenario.
                    background = outcome(element);
                    continue;
                }
                if (!"scenario".equals(type)) {
                    throw new IllegalArgumentException("Unexpected Cucumber element type: " + type);
                }
                Outcome result = background.combine(outcome(element));
                background = Outcome.PASSED;
                total++;
                switch (result) {
                    case PASSED -> passed++;
                    case FAILED -> {
                        failed++;
                        failedNames.add(element.path("name").asText());
                    }
                    case SKIPPED -> skipped++;
                }
            }
        }

        if (total == 0) {
            throw new IllegalArgumentException("Cucumber report contains no scenarios: " + report);
        }
        return new SummaryResult(total, passed, failed, skipped, failedNames);
    }

    private static Outcome outcome(JsonNode element) {
        JsonNode steps = element.get("steps");
        requireArray(steps, "Scenario/background steps");
        Outcome result = Outcome.PASSED;
        boolean hasResults = false;
        for (String section : List.of("before", "steps", "after")) {
            JsonNode entries = element.get(section);
            if (entries == null) {
                continue;
            }
            requireArray(entries, "Cucumber " + section);
            for (JsonNode entry : entries) {
                result = result.combine(status(entry));
                hasResults = true;
                if ("steps".equals(section)) {
                    result = result.combine(hooks(entry, "before"));
                    result = result.combine(hooks(entry, "after"));
                }
            }
        }
        return hasResults ? result : Outcome.SKIPPED;
    }

    private static Outcome hooks(JsonNode step, String section) {
        JsonNode hooks = step.get(section);
        Outcome result = Outcome.PASSED;
        if (hooks != null) {
            requireArray(hooks, "Step " + section + " hooks");
            for (JsonNode hook : hooks) {
                result = result.combine(status(hook));
            }
        }
        return result;
    }

    private static Outcome status(JsonNode entry) {
        String status = entry.path("result").path("status").asText();
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "passed" -> Outcome.PASSED;
            case "skipped" -> Outcome.SKIPPED;
            case "failed", "ambiguous", "undefined", "pending" -> Outcome.FAILED;
            default -> throw new IllegalArgumentException(
                    "Missing or unsupported Cucumber result status: " + status
            );
        };
    }

    private static void requireArray(JsonNode node, String description) {
        if (node == null || !node.isArray()) {
            throw new IllegalArgumentException(description + " must be a JSON array");
        }
    }

    private enum Outcome {
        PASSED, SKIPPED, FAILED;

        Outcome combine(Outcome other) { return ordinal() >= other.ordinal() ? this : other; }
    }
}
