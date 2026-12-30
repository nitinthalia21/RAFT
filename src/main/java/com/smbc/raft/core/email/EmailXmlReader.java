package com.smbc.raft.core.email;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Loads shared SMTP settings and optionally supplies framework-owned recipients. */
public class EmailXmlReader {
    private static final String EMAIL_CONFIG_PATH = "Config/email/email.xml";

    public EmailConfig read() { return read(EMAIL_CONFIG_PATH); }

    /** Backward-compatible reader for existing XML containing distributionList. */
    public EmailConfig read(String configPath) {
        Element root = EmailXmlSupport.readRoot(configPath);
        EmailConfig config = new EmailConfig();
        config.setSmtpHost(EmailXmlSupport.requiredText(root, "smtpHost"));
        config.setSmtpPort(EmailXmlSupport.requiredText(root, "smtpPort"));
        config.setFromAddress(EmailXmlSupport.requiredText(root, "fromAddress"));
        NodeList recipients = root.getElementsByTagName("distributionList");
        if (recipients.getLength() > 0) {
            config.setDistributionList(recipients.item(0).getTextContent().trim());
        }
        config.setSmtpAuth(EmailXmlSupport.requiredBoolean(root, "smtpAuth"));
        config.setStartTls(EmailXmlSupport.requiredBoolean(root, "startTls"));
        config.setConnectionTimeoutMillis(EmailXmlSupport.optionalPositiveInt(
                root, "connectionTimeoutMillis", config.getConnectionTimeoutMillis()));
        config.setReadTimeoutMillis(EmailXmlSupport.optionalPositiveInt(
                root, "readTimeoutMillis", config.getReadTimeoutMillis()));
        config.setWriteTimeoutMillis(EmailXmlSupport.optionalPositiveInt(
                root, "writeTimeoutMillis", config.getWriteTimeoutMillis()));
        return config;
    }

    /** Use this overload when the recipient list is owned by SFTR. */
    public EmailConfig readWithRecipients(String distributionList) {
        if (distributionList == null || distributionList.isBlank()) {
            throw new IllegalArgumentException("SFTR distributionList cannot be blank");
        }
        EmailConfig config = read();
        config.setDistributionList(distributionList.trim());
        return config;
    }
}
