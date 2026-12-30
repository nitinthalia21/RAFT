package com.smbc.raft.core.email;


import com.smbc.raft.report.MasterThoughtReportGenerator;
import jakarta.mail.internet.InternetAddress;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Generic post-Cucumber reporting; caller guarantees JSON formatter finalization. */
public final class FrameworkExecutionEmailService {
    private FrameworkExecutionEmailService() { }

    private static FrameworkEmailConfig configuration() {
        FrameworkEmailConfig config = new FrameworkEmailConfig();
        String enabled = System.getProperty("email.enabled", "true").trim();
        if (!enabled.equalsIgnoreCase("true") && !enabled.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException("email.enabled must be true or false");
        }
        config.setEmailEnabled(Boolean.parseBoolean(enabled));
        config.setFrameworkName(required(System.getProperty("framework.name"), "framework.name"));
        config.setEnvironment(required(System.getProperty("env"), "env"));
        config.setReportJsonPath(System.getProperty("cucumber.report.path", "target/cucumber.json"));
        config.setReportDirectoryPath(System.getProperty("masterthought.report.path", "target/Master-thoughtReport"));
        return config;
    }

    /** Called from the framework's BeforeSuite. Returns the prior shutdown property. */
    public static String prepareExecutionReport() throws Exception {
        FrameworkEmailConfig config = configuration();
        Path report = Path.of(required(config.getReportJsonPath(), "cucumber.report.path"));
        required(config.getReportDirectoryPath(), "masterthought.report.path");
        boolean dryRun = Boolean.getBoolean("cucumber.execution.dry-run");
        if (!dryRun) {
            Files.deleteIfExists(report);
        }
        String previous = System.getProperty(MasterThoughtReportGenerator.SHUTDOWN_GENERATION_PROPERTY);
        System.setProperty(MasterThoughtReportGenerator.SHUTDOWN_GENERATION_PROPERTY, "false");
        System.out.printf("[RAFT-EMAIL] PREPARED emailEnabled=%s report=%s%n",   // GUESS: message text
                config.isEmailEnabled(), report.toAbsolutePath());
        return previous;
    }

    public static void restoreShutdownGeneration(String previous) {
        if (previous == null) System.clearProperty(MasterThoughtReportGenerator.SHUTDOWN_GENERATION_PROPERTY);
        else System.setProperty(MasterThoughtReportGenerator.SHUTDOWN_GENERATION_PROPERTY, previous);
    }

    /** Called only after Cucumber's tearDownClass has closed the JSON formatter. */
    public static void sendAfterCucumber() throws Exception {
        FrameworkEmailConfig config = configuration();
        if (Boolean.getBoolean("cucumber.execution.dry-run")) {
            System.out.println("[RAFT-EMAIL] SEND_SKIPPED reason=dry-run");
            return;
        }
        Path json = Path.of(required(config.getReportJsonPath(), "cucumber.report.path"));
        if (!Files.isRegularFile(json) || Files.size(json) == 0) {
            throw new IllegalStateException("Cucumber JSON missing or empty: " + json.toAbsolutePath());
        }
        SummaryResult summary = ResultSummarizer.parseReport(json);
        MasterThoughtReportGenerator.generateReport(json,
                Path.of(required(config.getReportDirectoryPath(), "masterthought.report.path")),
                config.getFrameworkName() + " " + config.getEnvironment() + " Test Environment");
        if (!config.isEmailEnabled()) {
            System.out.println("[RAFT-EMAIL] SEND_SKIPPED reason=email-disabled");
            return;
        }
        String recipients = required(System.getProperty("email.recipients"), "email.recipients");
        if (recipients.contains("${")) throw new IllegalArgumentException("Unresolved email.recipients");
        InternetAddress[] addresses = InternetAddress.parse(recipients, true);
        if (addresses.length == 0) throw new IllegalArgumentException("No email recipients configured");
        for (InternetAddress address : addresses) address.validate();
        EmailConfig smtp = new EmailXmlReader().read();
        smtp.setDistributionList(recipients.trim());

        String mode = System.getProperty("email.mode", "masterthought").trim().toLowerCase(Locale.ROOT);
        if (!mode.equals("masterthought") && !mode.equals("summary"))
            throw new IllegalArgumentException("email.mode must be masterthought or summary");
        String override = System.getProperty("email.subject");
        if (override != null && (override.isBlank() || override.contains("\r")
                || override.contains("\n") || override.contains("${")))
            throw new IllegalArgumentException("Invalid email.subject");
        if (mode.equals("summary")) {
            ReportEmailService.sendExecutionReport(config, summary, List.of(),
                    (String subject, String html, java.io.File attachment) -> EmailManager.sendMail(
                            smtp, override == null ? subject : override, html, attachment));
        } else {
            ReportEmailService.sendMasterthoughtReport(config, summary,
                    (String subject, HtmlEmailContent content, java.io.File attachment) -> EmailManager.sendHtmlMail(
                            smtp, null, override == null ? subject : override, content, attachment),
                    /* GUESS: last argument "attachZip" was cut off */ true);
        }
    }

    // GUESS: helper body not visible
    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }
}
