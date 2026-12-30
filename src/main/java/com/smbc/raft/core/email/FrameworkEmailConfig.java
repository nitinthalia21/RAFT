package com.smbc.raft.core.email;

public class FrameworkEmailConfig {

    private boolean emailEnabled;

    private String frameworkName;

    private String environment;

    private String reportJsonPath;

    private String reportZipPath;

    private String reportDirectoryPath;

    public boolean isEmailEnabled() { return emailEnabled; }

    public void setEmailEnabled(boolean emailEnabled) { this.emailEnabled = emailEnabled; }

    public String getFrameworkName() { return frameworkName; }

    public void setFrameworkName(String frameworkName) { this.frameworkName = frameworkName; }

    public String getEnvironment() { return environment; }

    public void setEnvironment(String environment) { this.environment = environment; }

    public String getReportJsonPath() { return reportJsonPath; }

    public void setReportJsonPath(String reportJsonPath) { this.reportJsonPath = reportJsonPath; }

    public String getReportZipPath() { return reportZipPath; }

    public void setReportZipPath(String reportZipPath) { this.reportZipPath = reportZipPath; }

    public String getReportDirectoryPath() { return reportDirectoryPath; }

    public void setReportDirectoryPath(String reportDirectoryPath) { this.reportDirectoryPath = reportDirectoryPath; }
}
