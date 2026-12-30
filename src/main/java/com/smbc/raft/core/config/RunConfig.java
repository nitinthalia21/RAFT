package com.smbc.raft.core.config;

import com.smbc.raft.core.reporting.RaftReport;

import java.nio.file.Path;

public class RunConfig extends BaseConfig {

    private static RunConfig instance;

    private RunConfig() {
        Path runConfigFile = Path.of(System.getProperty("user.dir"), "Config\\env", System.getProperty("env") + ".xml");
        RaftReport.log("Using environment config : " + runConfigFile);
        readConfig(runConfigFile.toString());
    }

    public static RunConfig getInstance() {
        if (instance == null) {
            instance = new RunConfig();
        }
        return instance;
    }
}
