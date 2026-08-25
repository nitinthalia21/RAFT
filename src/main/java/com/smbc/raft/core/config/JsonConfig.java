package com.smbc.raft.core.config;

public class JsonConfig extends BaseConfig {

    public JsonConfig(String jsonPath) {
        readConfig(jsonPath);
    }
}
