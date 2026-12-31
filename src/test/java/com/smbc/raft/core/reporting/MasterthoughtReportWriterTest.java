package com.smbc.raft.core.reporting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class MasterthoughtReportWriterTest {

    /** A run where Extent asked for every screenshot, plus a PDF a step attached. */
    private static final String REPORT = "[{\"elements\":[{"
            + "\"steps\":[{"
            + "  \"embeddings\":[{\"name\":\"Expected PDF\"}],"
            + "  \"before\":[{\"embeddings\":[{\"name\":\"Screenshot - before step\"}]}],"
            + "  \"after\":[{\"embeddings\":[{\"name\":\"Screenshot - after step\"}]}]"
            + "},{"
            + "  \"after\":[{\"embeddings\":[{\"name\":\"Screenshot - before failed step\"},"
            + "                             {\"name\":\"Screenshot - failed step\"}]}]"
            + "}]}]}]";

    /** Masterthought is fixed to this: the failed step's screenshot and nothing else. */
    @Test
    public void masterthoughtKeepsOnlyTheFailedStepScreenshot() {
        assertEquals(List.of("Expected PDF", "Screenshot - failed step"), remaining(ScreenshotSettings.ON_FAILURE));
    }

    @Test
    public void aDisabledReportKeepsNoScreenshotButStillKeepsOtherAttachments() {
        assertEquals(List.of("Expected PDF"), remaining(ScreenshotSettings.OFF));
    }

    @Test
    public void showingEverythingRemovesNothing() {
        assertEquals(5, remaining(new ScreenshotSettings(
                ScreenshotSettings.Policy.ALWAYS, ScreenshotSettings.Phases.PRE_AND_POST)).size());
    }

    private static List<String> remaining(ScreenshotSettings screenshots) {
        JsonNode report = read();
        MasterthoughtReportWriter.removeScreenshots(report, screenshots);
        List<String> names = new ArrayList<>();
        report.findValues("embeddings").forEach(list -> list.forEach(e -> names.add(e.get("name").asText())));
        return names;
    }

    private static JsonNode read() {
        try {
            return new ObjectMapper().readTree(REPORT);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
