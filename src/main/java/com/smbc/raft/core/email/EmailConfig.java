package com.smbc.raft.core.email;

/**
 * SMTP settings used by {@link EmailManager}.
 *
 * <p>Usually loaded from {@code Config/email/email.xml} on the classpath by {@link EmailXmlReader};
 * callers may also build one in code. Timeouts default to 30 seconds and must be positive.
 */
public class EmailConfig {

    private String smtpHost;
    private String smtpPort;
    private String fromAddress;
    private String distributionList;
    private boolean smtpAuth;
    private boolean startTls;
    private int connectionTimeoutMillis = 30_000;
    private int readTimeoutMillis = 30_000;
    private int writeTimeoutMillis = 30_000;

    public String getSmtpHost() { return smtpHost; }

    public void setSmtpHost(String smtpHost) { this.smtpHost = smtpHost; }

    public String getSmtpPort() { return smtpPort; }

    public void setSmtpPort(String smtpPort) { this.smtpPort = smtpPort; }

    public String getFromAddress() { return fromAddress; }

    public void setFromAddress(String fromAddress) { this.fromAddress = fromAddress; }

    public String getDistributionList() { return distributionList; }

    public void setDistributionList(String distributionList) { this.distributionList = distributionList; }

    public boolean isSmtpAuth() { return smtpAuth; }

    public void setSmtpAuth(boolean smtpAuth) { this.smtpAuth = smtpAuth; }

    public boolean isStartTls() { return startTls; }

    public void setStartTls(boolean startTls) { this.startTls = startTls; }

    public int getConnectionTimeoutMillis() { return connectionTimeoutMillis; }

    public void setConnectionTimeoutMillis(int timeout) {
        this.connectionTimeoutMillis = requirePositiveTimeout(timeout);
    }

    public int getReadTimeoutMillis() { return readTimeoutMillis; }

    public void setReadTimeoutMillis(int timeout) { this.readTimeoutMillis = requirePositiveTimeout(timeout); }

    public int getWriteTimeoutMillis() { return writeTimeoutMillis; }

    public void setWriteTimeoutMillis(int timeout) { this.writeTimeoutMillis = requirePositiveTimeout(timeout); }

    private static int requirePositiveTimeout(int timeout) {
        if (timeout <= 0) {
            throw new IllegalArgumentException("Email timeout must be greater than zero milliseconds");
        }
        return timeout;
    }
}
