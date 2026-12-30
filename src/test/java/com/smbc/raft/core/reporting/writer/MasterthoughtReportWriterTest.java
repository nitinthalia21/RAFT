package com.smbc.raft.core.reporting.writer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.core.reporting.config.ScreenshotSettings;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class MasterthoughtReportWriterTest {

    private static final String REPORT = "[{\"elements\":[{"
            + "\"steps\":[{"
            + "  \"embeddings\":[{\"name\":\"Expected PDF\"}],"
            + "  \"before\":[{\"embeddings\":[{\"name\":\"Screenshot - pre step\"}]}],"
            + "  \"after\":[{\"embeddings\":[{\"name\":\"Screenshot - post step\"}]}]"
            + "},{"
            + "  \"after\":[{\"embeddings\":[{\"name\":\"Screenshot - failed step\"}]}]"
            + "}]}]}]";

    @Test
    public void failedScenarioOnlyKeepsTheFailedStepScreenshot() throws Exception {
        assertEquals(List.of("Expected PDF", "Screenshot - failed step"), remaining(true, false));
    }

    @Test
    public void bothFalseKeepsOnlyOtherAttachments() throws Exception {
        assertEquals(List.of("Expected PDF"), remaining(false, false));
    }

    @Test
    public void preAndPostKeepsEverything() throws Exception {
        assertEquals(4, remaining(false, true).size());
        assertEquals(4, remaining(true, true).size());
    }

    private static List<String> remaining(boolean failedScenario, boolean preAndPost) throws Exception {
        JsonNode report = new ObjectMapper().readTree(REPORT);
        MasterthoughtReportWriter.removeScreenshots(report, new ScreenshotSettings(failedScenario, preAndPost));
        List<String> names = new ArrayList<>();
        report.findValues("embeddings").forEach(list -> list.forEach(e -> names.add(e.get("name").asText())));
        return names;
    }
}
