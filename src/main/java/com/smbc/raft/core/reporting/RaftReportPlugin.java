package com.smbc.raft.core.reporting;

import com.smbc.raft.core.reporting.config.ReportConfig;
import com.smbc.raft.core.reporting.writer.ExtentReportWriter;
import com.smbc.raft.core.reporting.writer.MasterthoughtReportWriter;
import com.smbc.raft.core.xray.XrayCloudClient;
import io.cucumber.core.plugin.JsonFormatter;
import io.cucumber.messages.types.Envelope;
import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.EmbedEvent;
import io.cucumber.plugin.event.EventHandler;
import io.cucumber.plugin.event.EventPublisher;
import io.cucumber.plugin.event.TestCaseFinished;
import io.cucumber.plugin.event.TestCaseStarted;
import io.cucumber.plugin.event.TestSourceRead;
import io.cucumber.plugin.event.TestStepFinished;
import io.cucumber.plugin.event.TestStepStarted;
import io.cucumber.plugin.event.WriteEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The single entry point for RAFT reporting. Register it once in the runner class; which reports
 * are enabled and their screenshots are set in the profile config under {@code <Reporting>}
 * (see {@link ReportConfig}). No tags needed:
 * <pre>
 * plugin = {"pretty", "com.smbc.raft.core.reporting.RaftReportPlugin"}
 * </pre>
 * An optional argument such as {@code RaftReportPlugin:type=EXTENT} picks the reports in the
 * runner instead.
 * It listens to Cucumber's events and produces, in {@code outputDir}:
 * <ul>
 *   <li>the Cucumber JSON report ({@code jsonFile}),</li>
 *   <li>the Extent report, built live from the step events,</li>
 *   <li>the Masterthought report, built from the JSON once the run has finished,</li>
 *   <li>and publishes the JSON to Xray when Xray credentials are configured.</li>
 * </ul>
 * The plugin writes the JSON itself so that the Masterthought report and Xray always read a
 * complete file: Cucumber closes a JSON report only when the run finishes, after every
 * {@code @AfterAll} hook. Settings come from {@link ReportConfig}.
 */
public class RaftReportPlugin implements ConcurrentEventListener {

    private static final Logger LOG = LoggerFactory.getLogger(RaftReportPlugin.class);

    private static volatile boolean active;

    private final ReportConfig config;
    private final ExtentReportWriter extent;
    private EventHandler<Envelope> jsonWriter;

    /** Registered without options: every setting keeps its default. */
    public RaftReportPlugin() {
        this(null);
    }

    /**
     * Registered with options from the runner, e.g. {@code RaftReportPlugin:type=EXTENT}; they win
     * over the profile config. See {@link ReportConfig}.
     */
    public RaftReportPlugin(String options) {
        this.config = ReportConfig.fromOptions(options);
        ReportConfig.use(config);
        this.extent = config.isExtentEnabled() ? new ExtentReportWriter(config) : null;
    }

    /** True once the plugin is registered for this run; the legacy Xray hook then stands down. */
    public static boolean isActive() {
        return active;
    }

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        active = true;
        jsonWriter = openJsonWriter(config.getJsonFile());
        if (extent != null) {
            publisher.registerHandlerFor(TestSourceRead.class, extent::onSourceRead);
            publisher.registerHandlerFor(TestCaseStarted.class, extent::onTestCaseStarted);
            publisher.registerHandlerFor(TestStepStarted.class, extent::onTestStepStarted);
            publisher.registerHandlerFor(TestStepFinished.class, extent::onTestStepFinished);
            publisher.registerHandlerFor(WriteEvent.class, extent::onWrite);
            publisher.registerHandlerFor(EmbedEvent.class, extent::onEmbed);
            publisher.registerHandlerFor(TestCaseFinished.class, extent::onTestCaseFinished);
        }
        publisher.registerHandlerFor(Envelope.class, this::onEnvelope);
    }

    private synchronized void onEnvelope(Envelope envelope) {
        jsonWriter.receive(envelope);
        if (envelope.getTestRunFinished().isPresent()) {
            // The JSON writer has just closed the file, so every report below sees the whole run.
            if (extent != null) {
                runSafely("Extent report", () -> {
                    extent.flush();
                    LOG.info("Extent report: {}", config.getExtentFile().toAbsolutePath());
                });
            }
            if (config.isMasterthoughtEnabled()) {
                runSafely("Masterthought report", () -> MasterthoughtReportWriter.generate(config));
            }
            if (config.isXrayEnabled()) {
                runSafely("Xray publish", () -> new XrayCloudClient().publish(config.getJsonFile()));
            }
        }
    }

    /**
     * Cucumber's own JSON formatter, fed by this plugin rather than registered on the bus, so the
     * file is guaranteed to be closed before the reports above read it.
     */
    @SuppressWarnings("unchecked")
    private static EventHandler<Envelope> openJsonWriter(Path jsonFile) {
        JsonFormatter formatter;
        try {
            Path parent = jsonFile.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            formatter = new JsonFormatter(Files.newOutputStream(jsonFile));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create the Cucumber JSON report " + jsonFile, e);
        }
        EventHandler<Envelope>[] handler = new EventHandler[1];
        formatter.setEventPublisher(new EventPublisher() {
            @Override
            public <T> void registerHandlerFor(Class<T> eventType, EventHandler<T> eventHandler) {
                if (eventType == Envelope.class) {
                    handler[0] = (EventHandler<Envelope>) eventHandler;
                }
            }

            @Override
            public <T> void removeHandlerFor(Class<T> eventType, EventHandler<T> eventHandler) {
            }
        });
        if (handler[0] == null) {
            throw new IllegalStateException("Cucumber's JsonFormatter did not register for messages - "
                    + "check the cucumber-core version");
        }
        return handler[0];
    }

    /** A reporting problem is logged, never thrown, so it cannot fail the test run. */
    private static void runSafely(String task, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            LOG.error("{} failed", task, e);
        }
    }
}
