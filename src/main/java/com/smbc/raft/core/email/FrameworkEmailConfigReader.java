package com.smbc.raft.core.email;

import jakarta.mail.internet.InternetAddress;
import org.w3c.dom.Element;

/** Reads framework report settings and merges recipients with Core SMTP defaults. */
public class FrameworkEmailConfigReader {
    public FrameworkEmailConfig read(String configPath) {
        Element root = EmailXmlSupport.readRoot(configPath);
        FrameworkEmailConfig config = new FrameworkEmailConfig();
        config.setEmailEnabled(EmailXmlSupport.requiredBoolean(root, "emailEnabled"));
        config.setFrameworkName(EmailXmlSupport.requiredText(root, "frameworkName"));
        config.setEnvironment(EmailXmlSupport.requiredText(root, "environment"));
        config.setReportJsonPath(EmailXmlSupport.optionalText(root, "reportJsonPath"));
        config.setReportZipPath(EmailXmlSupport.optionalText(root, "reportZipPath"));
        config.setReportDirectoryPath(EmailXmlSupport.optionalText(root, "reportDirectoryPath"));
        return config;
    }

    /**
     * Loads SMTP settings from RAFT-Core email.xml, recipients from framework XML.
     * The optional override property is provided by the caller (e.g. sftr.email.recipients).
     */
    public EmailConfig readSmtpConfig(String frameworkConfigPath, String recipientOverrideProperty)
            throws Exception {
        Element root = EmailXmlSupport.readRoot(frameworkConfigPath);
        String recipients = EmailXmlSupport.optionalText(root, "distributionList");
        if (recipientOverrideProperty != null && !recipientOverrideProperty.isBlank()) {
            String override = System.getProperty(recipientOverrideProperty);
            if (override != null) {
                if (override.isBlank() || override.contains("${")) {
                    throw new IllegalArgumentException("Invalid recipient override: " + recipientOverrideProperty);
                }
                recipients = override.trim();
            }
        }
        if (recipients == null || recipients.isBlank()) {
            throw new IllegalArgumentException("Framework distributionList is required");
        }
        InternetAddress[] addresses = InternetAddress.parse(recipients, true);
        if (addresses.length == 0) {
            throw new IllegalArgumentException("At least one recipient is required");
        }
        for (InternetAddress address : addresses) {
            address.validate();
        }
        return new EmailXmlReader().readWithRecipients(recipients);
    }
}
