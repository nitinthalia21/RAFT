package com.smbc.raft.core.email;

import com.smbc.raft.report.MasterThoughtReportGenerator;
import net.masterthought.cucumber.ReportBuilder;
import org.apache.commons.text.StringEscapeUtils;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ReportEmailService {

    private ReportEmailService() {
    }

    /**
     * Legacy Cucumber entry point. The caller still owns report finalization and ZIP preparation.
     */
    public static void sendExecutionReport(String frameworkConfigPath) throws Exception {
        FrameworkEmailConfig config = new FrameworkEmailConfigReader().read(frameworkConfigPath);
        if (!config.isEmailEnabled()) {
            System.out.println("Email disabled for framework : " + config.getFrameworkName());
            return;
        }
        SummaryResult summary = ResultSummarizer.parseReport(config.getReportJsonPath());
        File attachment = null;
        if (config.getReportZipPath() != null && !config.getReportZipPath().isBlank()) {
            Path zip = Path.of(config.getReportZipPath());
            if (Files.exists(zip)) {
                attachment = zip.toFile();
            } else {
                System.out.printf("[RAFT-EMAIL] ATTACHMENT_SKIPPED reason=missing-legacy-zip path=%s%n",
                        zip.toAbsolutePath());
            }
        }
        sendPrepared(config, summary, attachment,
                config.getFrameworkName() + " Automation Execution Report", EmailManager::sendMail, "SMTP");
    }

    /**
     * Framework-neutral entry point. An empty attachment list explicitly requests a body-only email.
     */
    public static void sendExecutionReport(
            FrameworkEmailConfig config, SummaryResult summary, List<Path> attachments
    ) throws Exception {
        sendExecutionReport(config, summary, attachments, EmailManager::sendMail, "SMTP");
    }

    /**
     * Allows a caller-configured SMTP sender or an offline test transport.
     */
    public static void sendExecutionReport(
            FrameworkEmailConfig config, SummaryResult summary, List<Path> attachments, MailSender sender
    ) throws Exception {
        sendExecutionReport(config, summary, attachments, sender, "CUSTOM");
    }

    /** Standard Masterthought email, including the ZIP attachment. */
    public static void sendMasterthoughtReport(FrameworkEmailConfig config, SummaryResult summary)
            throws Exception {
        sendMasterthoughtReport(config, summary, EmailManager::sendHtmlMail, "SMTP", defaultAttachZip());
    }

    /** Existing custom sender API, preserving ZIP attachment behavior. */
    public static void sendMasterthoughtReport(
            FrameworkEmailConfig config, SummaryResult summary, HtmlMailSender sender
    ) throws Exception {
        sendMasterthoughtReport(config, summary, sender, "CUSTOM", defaultAttachZip());
    }

    /** Defaults to attaching the ZIP; the diagnostic system property can disable it. */
    private static boolean defaultAttachZip() {
        boolean attachZip = !Boolean.parseBoolean(
                System.getProperty("sftr.email.skipZipAttachment", "false")
        );
        return attachZip;
    }

    /** Diagnostic API using the default SMTP sender. */
    public static void sendMasterthoughtReport(
            FrameworkEmailConfig config, SummaryResult summary, boolean attachZip
    ) throws Exception {
        sendMasterthoughtReport(config, summary, EmailManager::sendHtmlMail, "SMTP", attachZip);
    }

    /** Diagnostic API retaining the caller's SMTP sender, as used by SFTR. */
    public static void sendMasterthoughtReport(
            FrameworkEmailConfig config, SummaryResult summary,
            HtmlMailSender sender, boolean attachZip
    ) throws Exception {
        sendMasterthoughtReport(config, summary, sender, "CUSTOM", attachZip);
    }

    private static void sendMasterthoughtReport(
            FrameworkEmailConfig config, SummaryResult summary,
            HtmlMailSender sender, String transport, boolean attachZip
    ) throws Exception {
        Objects.requireNonNull(config, "config");
        if (!config.isEmailEnabled()) {
            System.out.printf("[RAFT-EMAIL] SEND_SKIPPED framework=%s reason=email-disabled%n",
                    config.getFrameworkName());
            return;
        }
        validate(config, summary);
        Objects.requireNonNull(sender, "sender");
        Path directory = Path.of(requireText(config.getReportDirectoryPath(), "reportDirectoryPath"));
        HtmlEmailContent content = MasterthoughtEmailRenderer.render(directory);

        // Add an optional Bamboo build-results link while preserving inline charts.
        content = withBambooReportLink(content);

        File emailAttachment = null;
        if (attachZip) {
            emailAttachment = ReportZipper.zipPaths(
                    List.of(
                            directory.resolve(ReportBuilder.BASE_DIRECTORY),
                            directory.resolve(MasterThoughtReportGenerator.EMAIL_ASSETS_DIRECTORY),
                            directory.resolve(MasterThoughtReportGenerator.SOURCE_JSON)
                    ),
                    directory,
                    Path.of(requireText(config.getReportZipPath(), "reportZipPath"))
            );
        } else {
            System.out.printf("[RAFT-EMAIL] ZIP_GENERATION_SKIPPED inlineImages=%d%n",
                    content.getInlineImages().size());
        }
        sendContent(config, summary, emailAttachment, config.getFrameworkName() + " Execution Report",
                content, sender, transport);
    }

    private static HtmlEmailContent withBambooReportLink(HtmlEmailContent content) {
        // Explicit properties take precedence; otherwise use Bamboo plan variables.
        String url = System.getProperty("sftr.report.buildUrl", "").trim();
        String allowedHost = System.getProperty("sftr.report.allowedHost", "").trim();
        if (url.isEmpty()) {
            String base = System.getenv("bamboo_sftrBambooBaseUrl");
            String buildKey = System.getenv("bamboo_buildResultKey");
            if (base != null && !base.isBlank() && buildKey != null
                    && buildKey.matches("[A-Za-z0-9_-]+")) {
                // Bamboo build result Artifacts tab (not a direct report HTML file).
                url = base.replaceAll("/+$", "") + "/browse/" + buildKey + "/artifact";
            }
        }
        if (allowedHost.isEmpty()) {
            String hostVariable = System.getenv("bamboo_sftrBambooHost");
            if (hostVariable != null) allowedHost = hostVariable.trim();
        }
        if (url.isEmpty()) {
            System.out.println("[RAFT-EMAIL] BAMBOO_REPORT_LINK_CONFIGURED=false reason=missing-build-url");
            return content;
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid Bamboo artifact URL", exception);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getFragment() != null || uri.getPort() != -1
                || allowedHost.isEmpty()
                || !uri.getHost().equalsIgnoreCase(allowedHost)) {
            throw new IllegalArgumentException("Bamboo artifact URL must use HTTPS and the configured approved host");
        }
        String escaped = StringEscapeUtils.escapeHtml4(url);
        String button = "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"margin-top:24px\"><tr><td style=\"background-color:#0078D4;"
                + "padding:12px 20px\"><a href=\"" + escaped + "\" "
                + "style=\"color:#ffffff;font-family:Arial,sans-serif;"
                + "font-weight:bold;text-decoration:none\">"
                + "View Complete Report in Bamboo</a></td></tr></table>";
        org.jsoup.nodes.Document emailDocument = org.jsoup.Jsoup.parse(content.getHtml());
        org.jsoup.nodes.Element slot = emailDocument.getElementById("bamboo-report-link-slot");
        if (slot == null) {
            throw new IllegalStateException("Bamboo report link insertion point is missing");
        }
        slot.html(button);
        String updated = emailDocument.outerHtml();
        System.out.println("[RAFT-EMAIL] BAMBOO_REPORT_LINK_CONFIGURED=true");
        return new HtmlEmailContent(updated, content.getInlineImages());
    }

    private static void sendExecutionReport(
            FrameworkEmailConfig config, SummaryResult summary, List<Path> attachments,
            MailSender sender, String transport
    ) throws Exception {
        Objects.requireNonNull(config, "config");
        if (!config.isEmailEnabled()) {
            System.out.printf("[RAFT-EMAIL] SEND_SKIPPED framework=%s reason=email-disabled%n",
                    config.getFrameworkName());
            return;
        }
        validate(config, summary);
        Objects.requireNonNull(sender, "sender");
        List<Path> files = List.copyOf(attachments);
        File attachment = null;
        if (!files.isEmpty()) {
            String zipPath = requireText(config.getReportZipPath(), "reportZipPath");
            attachment = ReportZipper.zipFiles(files, Path.of(zipPath));
        }
        sendPrepared(config, summary, attachment,
                config.getFrameworkName() + " Execution Report", sender, transport);
    }

    private static void sendPrepared(
            FrameworkEmailConfig config, SummaryResult summary, File attachment,
            String subject, MailSender sender, String transport
    ) throws Exception {
        validate(config, summary);
        sendContent(config, summary, attachment, subject,
                new HtmlEmailContent(buildHtml(summary, config), Map.of()),
                (String mailSubject, HtmlEmailContent content, File file) ->
                        sender.send(mailSubject, content.getHtml(), file),
                transport);
    }

    private static void sendContent(
            FrameworkEmailConfig config, SummaryResult summary, File attachment, String subject,
            HtmlEmailContent content, HtmlMailSender sender, String transport
    ) throws Exception {
        validate(config, summary);
        System.out.printf(
                "[RAFT-EMAIL] SUMMARY framework=%s env=%s total=%d passed=%d failed=%d skipped=%d%n",
                config.getFrameworkName(), config.getEnvironment(), summary.getTotalTests(),
                summary.getPassedTests(), summary.getFailedTests(), summary.getSkippedTests()
        );
        if (attachment != null) {
            if (!attachment.isFile() || !attachment.canRead()) {
                throw new IllegalArgumentException("Email attachment is missing or unreadable: " + attachment);
            }
            System.out.printf("[RAFT-EMAIL] ATTACHMENT_READY path=%s sizeBytes=%d%n",
                    attachment.getAbsolutePath(), attachment.length());
        }
        System.out.printf("[RAFT-EMAIL] SEND_ATTEMPT framework=%s transport=%s%n",
                config.getFrameworkName(), transport);
        boolean sendCompleted = false;
        try {
            sender.send(subject, content, attachment);
            sendCompleted = true;
        } finally {
            if (!sendCompleted) {
                System.err.printf("[RAFT-EMAIL] SEND_FAILED framework=%s transport=%s; see delivery exception.%n",
                        config.getFrameworkName(), transport);
            }
        }
        System.out.printf(
                "[RAFT-EMAIL] SEND_ACCEPTED framework=%s transport=%s; inbox delivery is not verified.%n",
                config.getFrameworkName(), transport
        );
    }

    private static void validate(FrameworkEmailConfig config, SummaryResult summary) {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(summary, "summary");
        requireText(config.getFrameworkName(), "frameworkName");
        requireText(config.getEnvironment(), "environment");
        if (summary.getTotalTests() == 0) {
            throw new IllegalArgumentException("Execution summary contains no tests");
        }
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }

    private static String buildHtml(SummaryResult summary, FrameworkEmailConfig config) {
        return """
                <html><body>
                <h2>%s Execution Report</h2>
                <p>Environment : %s</p>
                <table border="1">
                <tr><td>Total</td><td>%d</td></tr>
                <tr><td>Passed</td><td>%d</td></tr>
                <tr><td>Failed</td><td>%d</td></tr>
                <tr><td>Skipped</td><td>%d</td></tr>
                </table>
                </body></html>
                """.formatted(
                StringEscapeUtils.escapeHtml4(config.getFrameworkName()),
                StringEscapeUtils.escapeHtml4(config.getEnvironment()),
                summary.getTotalTests(), summary.getPassedTests(),
                summary.getFailedTests(), summary.getSkippedTests()
        );
    }
}
