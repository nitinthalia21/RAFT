package com.smbc.raft.core.email;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * Sends HTML emails over SMTP.
 *
 * <p>The short overloads read the SMTP settings from {@code Config/email/email.xml}
 * (see {@link EmailXmlReader}). When {@code smtpAuth} is true the caller must pass an
 * {@link Authenticator}; credentials are never read from the XML.
 */
public class EmailManager {

    private EmailManager() {
    }

    public static void sendMail(String subject, String htmlBody, File attachment) throws Exception {
        File optionalAttachment = attachment;
        if (attachment != null && !attachment.exists()) {
            System.out.printf("[RAFT-EMAIL] ATTACHMENT_SKIPPED reason=missing-legacy-attachment path=%s%n",
                    attachment.getAbsolutePath());
            optionalAttachment = null;
        }
        sendMail(new EmailXmlReader().read(), subject, htmlBody, optionalAttachment);
    }

    public static void sendMail(
            EmailConfig config, String subject, String htmlBody, File attachment
    ) throws Exception {
        sendMail(config, null, subject, htmlBody, attachment);
    }

    public static void sendMail(
            EmailConfig config, Authenticator authenticator, String subject, String htmlBody, File attachment
    ) throws Exception {
        Transport.send(createMessage(config, authenticator, subject, htmlBody, attachment));
    }

    public static void sendHtmlMail(String subject, HtmlEmailContent content, File attachment) throws Exception {
        sendHtmlMail(new EmailXmlReader().read(), null, subject, content, attachment);
    }

    public static void sendHtmlMail(
            EmailConfig config, Authenticator authenticator,
            String subject, HtmlEmailContent content, File attachment
    ) throws Exception {
        Transport.send(createMessage(config, authenticator, subject, content, attachment));
    }

    static MimeMessage createMessage(
            EmailConfig config, Authenticator authenticator, String subject, String htmlBody, File attachment
    ) throws MessagingException, IOException {
        return createMessage(config, authenticator, subject,
                new HtmlEmailContent(htmlBody, Map.of()), attachment);
    }

    static MimeMessage createMessage(
            EmailConfig config,
            Authenticator authenticator,
            String subject,
            HtmlEmailContent content,
            File attachment
    ) throws MessagingException, IOException {

        Objects.requireNonNull(config, "config");
        requireText(config.getSmtpHost(), "smtpHost");

        String port = requireText(config.getSmtpPort(), "smtpPort");

        try {
            int value = Integer.parseInt(port);

            if (value < 1 || value > 65535) {
                throw new IllegalArgumentException(
                        "smtpPort must be between 1 and 65535");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "smtpPort must be between 1 and 65535", exception);
        }

        requireText(subject, "subject");
        Objects.requireNonNull(content, "content");

        if (config.isSmtpAuth() && authenticator == null) {
            throw new IllegalArgumentException(
                    "SMTP authentication requires a caller-supplied Authenticator");
        }

        // SMTP configuration
        Properties props = new Properties();

        props.setProperty("mail.smtp.host", config.getSmtpHost());
        props.setProperty("mail.smtp.port", port);
        props.setProperty("mail.smtp.auth",
                String.valueOf(config.isSmtpAuth()));
        props.setProperty("mail.smtp.starttls.enable",
                String.valueOf(config.isStartTls()));
        props.setProperty("mail.smtp.connectiontimeout",
                String.valueOf(config.getConnectionTimeoutMillis()));
        props.setProperty("mail.smtp.timeout",
                String.valueOf(config.getReadTimeoutMillis()));
        props.setProperty("mail.smtp.writetimeout",
                String.valueOf(config.getWriteTimeoutMillis()));

        MimeMessage message = new MimeMessage(
                Session.getInstance(props, authenticator));

        // Sender
        InternetAddress from = new InternetAddress(
                requireText(config.getFromAddress(), "fromAddress"));

        from.validate();
        message.setFrom(from);

        // Recipients
        InternetAddress[] recipients = InternetAddress.parse(
                requireText(config.getDistributionList(), "distributionList"),
                true);

        if (recipients.length == 0) {
            throw new IllegalArgumentException(
                    "At least one email recipient is required");
        }

        for (InternetAddress recipient : recipients) {
            recipient.validate();
        }

        message.setRecipients(Message.RecipientType.TO, recipients);

        message.setSubject(
                subject,
                StandardCharsets.UTF_8.name());

        message.setSentDate(new Date());

        // STEP 1: Create HTML body
        MimeBodyPart htmlPart = new MimeBodyPart();

        htmlPart.setContent(
                content.getHtml(),
                "text/html; charset=UTF-8");

        // STEP 2: Create outer multipart/mixed
        MimeMultipart multipart = new MimeMultipart("mixed");

        if (content.getInlineImages().isEmpty()) {

            // Existing summary email behavior
            multipart.addBodyPart(htmlPart);

        } else {

            // STEP 3: Define HTML root Content-ID
            String htmlRootCid = "<sftr-html-root>";

            htmlPart.setHeader("Content-ID", htmlRootCid);

            // STEP 4: Create multipart/related
            MimeMultipart related = new MimeMultipart("related");

            // HTML must be the first body part
            related.addBodyPart(htmlPart);

            // STEP 5: Add inline graphical images
            for (Map.Entry<String, Path> image :
                    content.getInlineImages().entrySet()) {

                Path path = image.getValue();

                if (!Files.isRegularFile(path)
                        || !Files.isReadable(path)) {

                    throw new IOException(
                            "Inline image is missing or unreadable: " + path);
                }

                MimeBodyPart inline = new MimeBodyPart();

                inline.attachFile(path.toFile());

                inline.setDisposition(Part.INLINE);

                // Content-ID must match HTML cid references
                inline.setHeader(
                        "Content-ID",
                        "<" + image.getKey() + ">");

                related.addBodyPart(inline);
            }

            // STEP 6: Create related MIME container
            MimeBodyPart relatedBody = new MimeBodyPart();

            relatedBody.setContent(related);

            // Explicit MIME metadata
            String relatedContentType =
                    related.getContentType()
                            + "; type=\"text/html\""
                            + "; start=\"" + htmlRootCid + "\"";

            relatedBody.setHeader(
                    "Content-Type",
                    relatedContentType);

            // Add related container to outer mixed multipart
            multipart.addBodyPart(relatedBody);
        }

        // STEP 7: Attach Masterthought ZIP
        if (attachment != null) {

            if (!attachment.isFile() || !attachment.canRead()) {
                throw new IOException(
                        "Email attachment is missing or unreadable: "
                                + attachment);
            }

            MimeBodyPart attachmentPart = new MimeBodyPart();

            attachmentPart.attachFile(attachment);

            attachmentPart.setDisposition(Part.ATTACHMENT);

            multipart.addBodyPart(attachmentPart);
        }

        // STEP 8: Set final MIME message
        message.setContent(multipart);

        message.saveChanges();

        return message;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }
}
