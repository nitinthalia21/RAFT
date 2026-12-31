package com.smbc.raft.core.reporting;

import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.MediaEntityBuilder;
import com.aventstack.extentreports.markuputils.MarkupHelper;
import com.aventstack.extentreports.reporter.ExtentSparkReporter;
import com.aventstack.extentreports.reporter.configuration.Theme;
import com.smbc.raft.core.reporting.ScreenshotSettings.Trigger;
import io.cucumber.plugin.event.DataTableArgument;
import io.cucumber.plugin.event.DocStringArgument;
import io.cucumber.plugin.event.EmbedEvent;
import io.cucumber.plugin.event.HookTestStep;
import io.cucumber.plugin.event.HookType;
import io.cucumber.plugin.event.PickleStepTestStep;
import io.cucumber.plugin.event.Result;
import io.cucumber.plugin.event.Step;
import io.cucumber.plugin.event.StepArgument;
import io.cucumber.plugin.event.TestCase;
import io.cucumber.plugin.event.TestCaseFinished;
import io.cucumber.plugin.event.TestCaseStarted;
import io.cucumber.plugin.event.TestSourceRead;
import io.cucumber.plugin.event.TestStepFinished;
import io.cucumber.plugin.event.TestStepStarted;
import io.cucumber.plugin.event.WriteEvent;
import org.apache.commons.text.StringEscapeUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the Extent (Spark) report from Cucumber events: one test per scenario, one node per
 * step. Logs and attachments land on the step that produced them: Before/After hook output on the
 * scenario, BeforeStep output on the step about to run, AfterStep output on the step that just ran.
 * No tags are involved, so UI and API scenarios are reported the same way.
 * <p>
 * Events of parallel scenarios interleave; state is kept per test case id and every handler is
 * synchronized, so this writer is safe with Cucumber's parallel execution.
 */
public class ExtentReportWriter {

    private static final Pattern FEATURE_LINE = Pattern.compile("^\\s*Feature:\\s*(.+?)\\s*$", Pattern.MULTILINE);

    private final ExtentReports extent = new ExtentReports();
    private final ScreenshotSettings screenshots;
    private final Path attachmentsDir;
    private final Map<URI, String> featureNames = new HashMap<>();
    private final Map<UUID, ScenarioNodes> scenarios = new HashMap<>();
    private int attachmentCount;

    public ExtentReportWriter(ReportConfig config) {
        Path reportFile = config.getExtentFile().toAbsolutePath();
        this.screenshots = config.getExtentScreenshots();
        this.attachmentsDir = reportFile.getParent().resolve("attachments");

        ExtentSparkReporter spark = new ExtentSparkReporter(reportFile.toString());
        spark.config().setReportName(config.getReportName());
        spark.config().setDocumentTitle(config.getReportName());
        spark.config().setTheme(Theme.STANDARD);
        // Spark repeats a test's tags on every one of its nodes; a scenario's tags belong to the
        // scenario, so they are shown once, in its header, and still drive the Tags view.
        spark.config().setCss(".node-attr { display: none; }");
        extent.attachReporter(spark);

        putSystemInfo("Category view", "Gherkin tags + feature names - a grouping index, not a test count");
        putSystemInfo("Environment", System.getProperty("env"));
        putSystemInfo("Profile", System.getProperty("profile"));
        putSystemInfo("OS", System.getProperty("os.name"));
        putSystemInfo("Java", System.getProperty("java.version"));
    }

    public synchronized void onSourceRead(TestSourceRead event) {
        Matcher feature = FEATURE_LINE.matcher(event.getSource());
        featureNames.put(event.getUri(), feature.find() ? feature.group(1) : fileName(event.getUri()));
    }

    public synchronized void onTestCaseStarted(TestCaseStarted event) {
        TestCase testCase = event.getTestCase();
        String featureName = featureNames.getOrDefault(testCase.getUri(), fileName(testCase.getUri()));
        ExtentTest test = extent.createTest(testCase.getName(),
                escape("Feature: " + featureName + " (" + fileName(testCase.getUri()) + ":" + testCase.getLocation().getLine() + ")"));
        // The scenario's tags plus its feature, so the Category view lists every scenario, tagged
        // or not; a scenario with no tag at all would otherwise be missing from it. The "Feature-"
        // prefix keeps the two kinds of entry apart, so the view reads as the grouping index it is
        // rather than as a count of scenarios. Spark keeps categories in a space-separated
        // attribute and drops the spaces inside a name, so the feature's spaces become hyphens
        // instead of vanishing ("Feature-Customer-login").
        List<String> categories = new ArrayList<>(testCase.getTags());
        categories.add("Feature-" + featureName.trim().replaceAll("\\s+", "-"));
        test.assignCategory(categories.toArray(new String[0]));
        scenarios.put(testCase.getId(), new ScenarioNodes(test));
    }

    public synchronized void onTestStepStarted(TestStepStarted event) {
        ScenarioNodes nodes = scenarios.get(event.getTestCase().getId());
        if (nodes == null) {
            return;
        }
        if (event.getTestStep() instanceof PickleStepTestStep) {
            Step step = ((PickleStepTestStep) event.getTestStep()).getStep();
            nodes.current = nodes.test.createNode(escape(step.getKeyword() + step.getText()));
            nodes.forNextStep.forEach(entry -> entry.accept(nodes.current));
            nodes.forNextStep.clear();
            nodes.inBeforeStepHook = false;
            logArgument(nodes.current, step.getArgument());
        } else if (event.getTestStep() instanceof HookTestStep) {
            HookType hookType = ((HookTestStep) event.getTestStep()).getHookType();
            if (hookType == HookType.BEFORE || hookType == HookType.AFTER) {
                nodes.current = nodes.test;
            }
            // BeforeStep output belongs to the step that has not started yet, so hold it back
            nodes.inBeforeStepHook = hookType == HookType.BEFORE_STEP;
        }
    }

    public synchronized void onTestStepFinished(TestStepFinished event) {
        ScenarioNodes nodes = scenarios.get(event.getTestCase().getId());
        if (nodes == null) {
            return;
        }
        Result result = event.getResult();
        if (event.getTestStep() instanceof PickleStepTestStep) {
            applyStepStatus(nodes.current, result);
        } else if (event.getTestStep() instanceof HookTestStep && !result.getStatus().isOk()) {
            nodes.current.fail(escape("Hook failed: " + event.getTestStep().getCodeLocation()));
            if (result.getError() != null) {
                nodes.current.fail(result.getError());
            }
        }
    }

    public synchronized void onWrite(WriteEvent event) {
        ScenarioNodes nodes = scenarios.get(event.getTestCase().getId());
        if (nodes != null) {
            String text = formatText(event.getText());
            nodes.log(node -> node.info(text));
        }
    }

    public synchronized void onEmbed(EmbedEvent event) {
        ScenarioNodes nodes = scenarios.get(event.getTestCase().getId());
        if (nodes == null) {
            return;
        }
        String name = event.getName() != null ? event.getName() : "attachment";
        boolean filteredOut = Trigger.fromLabel(name).map(trigger -> !screenshots.shows(trigger)).orElse(false);
        if (filteredOut) {
            return;
        }
        String mediaType = event.getMediaType() == null ? "" : event.getMediaType();
        if (mediaType.startsWith("image/")) {
            String base64 = Base64.getEncoder().encodeToString(event.getData());
            nodes.log(node -> node.info(escape(name), MediaEntityBuilder.createScreenCaptureFromBase64String(base64, name).build()));
        } else if (mediaType.startsWith("text/")) {
            String text = escape(name) + formatText(new String(event.getData(), StandardCharsets.UTF_8));
            nodes.log(node -> node.info(text));
        } else {
            String fileName = saveAttachment(event.getData(), name, mediaType);
            nodes.log(node -> node.info("<a href='attachments/" + fileName + "' target='_blank'>" + escape(name) + "</a>"));
        }
    }

    public synchronized void onTestCaseFinished(TestCaseFinished event) {
        scenarios.remove(event.getTestCase().getId());
    }

    public synchronized void flush() {
        extent.flush();
    }

    private static void applyStepStatus(ExtentTest node, Result result) {
        String duration = " (" + result.getDuration().toMillis() + " ms)";
        switch (result.getStatus()) {
            case PASSED -> node.pass("Passed" + duration);
            case FAILED, AMBIGUOUS -> {
                if (result.getError() != null) {
                    node.fail(result.getError());
                } else {
                    node.fail(result.getStatus() + duration);
                }
            }
            case UNDEFINED -> node.warning("Undefined - no step definition matches this step");
            case PENDING -> node.skip("Pending" + (result.getError() != null ? ": " + escape(result.getError().getMessage()) : ""));
            default -> node.skip("Skipped");
        }
    }

    private static void logArgument(ExtentTest node, StepArgument argument) {
        if (argument instanceof DataTableArgument) {
            List<List<String>> cells = ((DataTableArgument) argument).cells();
            String[][] table = cells.stream()
                    .map(row -> row.stream().map(ExtentReportWriter::escape).toArray(String[]::new))
                    .toArray(String[][]::new);
            node.info(MarkupHelper.createTable(table));
        } else if (argument instanceof DocStringArgument) {
            node.info(formatText(((DocStringArgument) argument).getContent()));
        }
    }

    /** Non-image, non-text attachments (PDFs, spreadsheets...) are saved beside the report and linked. */
    private String saveAttachment(byte[] data, String name, String mediaType) {
        String fileName = (++attachmentCount) + "-" + name.replaceAll("[^A-Za-z0-9._-]", "_") + extension(mediaType);
        try {
            Files.createDirectories(attachmentsDir);
            Files.write(attachmentsDir.resolve(fileName), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save report attachment " + fileName, e);
        }
        return fileName;
    }

    private static String extension(String mediaType) {
        return switch (mediaType) {
            case "application/pdf" -> ".pdf";
            case "application/json" -> ".json";
            case "application/xml" -> ".xml";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> ".xlsx";
            default -> ".bin";
        };
    }

    private static String formatText(String text) {
        if (text == null) {
            return "";
        }
        return text.contains("\n") ? "<pre>" + escape(text) + "</pre>" : escape(text);
    }

    private static String escape(String text) {
        return StringEscapeUtils.escapeHtml4(text);
    }

    private static String fileName(URI uri) {
        String path = uri.toString();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private void putSystemInfo(String key, String value) {
        if (value != null && !value.isBlank()) {
            extent.setSystemInfo(key, value);
        }
    }

    /** The Extent test of a running scenario and where its output currently goes. */
    private static final class ScenarioNodes {
        private final ExtentTest test;
        private ExtentTest current;
        private boolean inBeforeStepHook;
        private final List<Consumer<ExtentTest>> forNextStep = new ArrayList<>();

        private ScenarioNodes(ExtentTest test) {
            this.test = test;
            this.current = test;
        }

        private void log(Consumer<ExtentTest> entry) {
            if (inBeforeStepHook) {
                forNextStep.add(entry);
            } else {
                entry.accept(current);
            }
        }
    }
}
