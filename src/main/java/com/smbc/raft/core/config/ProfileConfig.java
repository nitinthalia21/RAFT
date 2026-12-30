package com.smbc.raft.core.config;

import java.nio.file.Path;

public class ProfileConfig extends BaseConfig {

    private static ProfileConfig instance;

    private ProfileConfig() {
        String profileXML = System.getProperty("profile");
        if (profileXML == null) {
            profileXML = "default";
        }
        Path profileConfigFile = Path.of(System.getProperty("user.dir"), "config/profile", profileXML + ".xml");
        readConfig(profileConfigFile.toString());
    }

    public static ProfileConfig getInstance() {
        if (instance == null) {
            instance = new ProfileConfig();
        }
        return instance;
    }
}
