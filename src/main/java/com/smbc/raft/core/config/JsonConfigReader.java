package com.smbc.raft.core.config;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class JsonConfigReader implements ConfigReader {

    @Override
    public Map<String, Object> readConfiguration(Path filePath) throws IOException {
        String jsonContent = new String(Files.readAllBytes(filePath));
        JSONObject jsonObject = new JSONObject(jsonContent);
        return jsonObject.toMap();
    }
}
