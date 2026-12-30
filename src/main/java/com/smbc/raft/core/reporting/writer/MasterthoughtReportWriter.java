package com.smbc.raft.core.reporting.writer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.smbc.raft.core.reporting.config.ReportConfig;
import com.smbc.raft.core.reporting.config.ScreenshotSettings;
import com.smbc.raft.core.reporting.screenshot.ScreenshotTrigger;
import net.masterthought.cucumber.Configuration;
import net.masterthought.cucumber.ReportBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;

/**
 * Builds the Masterthought (cucumber-reporting) HTML report from the Cucumber JSON file. Step logs
 * appear as step output, attachments as step embeddings. Screenshots that
 * {@code <Masterthought><ScreenshotPolicy>/<ScreenshotPhases>} do not ask for are removed from a
 * copy of the JSON, so the original file (used by Xray) keeps everything.
 */
public final class MasterthoughtReportWriter {

    private static final Logger LOG = LoggerFactory.getLogger(MasterthoughtReportWriter.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MasterthoughtReportWriter() {
    }

    public static void generate(ReportConfig config) {
        Path json = config.getJsonFile();
        if (!hasContent(json)) {
            LOG.warn("Cucumber JSON report {} is missing or empty - skipping Masterthought report", json);
            return;
        }
        Path input = config.getMasterthoughtScreenshots().showsAll()
                ? json : filteredCopy(json, config.getOutputDir().resolve("masterthought"), config.getMasterthoughtScreenshots());

        Configuration configuration = new Configuration(config.getOutputDir().toFile(), config.getReportName());
        if (config.getMasterthoughtBuildNumber() != null) {
            configuration.setBuildNumber(config.getMasterthoughtBuildNumber());
        }
        addClassification(configuration, "Environment", System.getProperty("env"));
        addClassification(configuration, "Profile", System.getProperty("profile"));
        addClassification(configuration, "OS", System.getProperty("os.name"));
        addClassification(configuration, "Java", System.getProperty("java.version"));

        new ReportBuilder(List.of(input.toString()), configuration).generateReports();
        LOG.info("Masterthought report: {}", config.getOutputDir().resolve("cucumber-html-reports/overview-features.html").toAbsolutePath());
    }

    private static Path filteredCopy(Path json, Path folder, ScreenshotSettings screenshots) {
        try {
            JsonNode report = MAPPER.readTree(json.toFile());
            removeScreenshots(report, screenshots);
            Files.createDirectories(folder);
            Path copy = folder.resolve(json.getFileName());
            MAPPER.writeValue(copy.toFile(), report);
            return copy;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot prepare the Masterthought copy of " + json, e);
        }
    }

    /**
     * Removes, anywhere in a Cucumber JSON tree (steps, step hooks, scenario hooks), every
     * embedding that is a RAFT screenshot the filter does not allow. Other attachments stay.
     */
    static void removeScreenshots(JsonNode node, ScreenshotSettings screenshots) {
        if (node.isArray()) {
            node.forEach(child -> removeScreenshots(child, screenshots));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        JsonNode embeddings = node.get("embeddings");
        if (embeddings instanceof ArrayNode) {
            Iterator<JsonNode> each = embeddings.iterator();
            while (each.hasNext()) {
                String name = each.next().path("name").asText(null);
                if (ScreenshotTrigger.fromLabel(name).map(trigger -> !screenshots.shows(trigger)).orElse(false)) {
                    each.remove();
                }
            }
        }
        node.forEach(child -> removeScreenshots(child, screenshots));
    }

    private static boolean hasContent(Path file) {
        try {
            return Files.exists(file) && Files.size(file) > 0;
        } catch (IOException e) {
            return false;
        }
    }

    private static void addClassification(Configuration configuration, String name, String value) {
        if (value != null && !value.isBlank()) {
            configuration.addClassifications(name, value);
        }
    }
}
