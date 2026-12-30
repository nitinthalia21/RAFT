package com.smbc.raft.core.config;

import org.json.JSONObject;
import org.json.XML;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class XmlConfigReader implements ConfigReader {

    @Override
    public Map<String, Object> readConfiguration(Path filePath) throws IOException {
        String xmlContent = new String(Files.readAllBytes(filePath));
        JSONObject jsonObject = XML.toJSONObject(xmlContent);
        return jsonObject.toMap();
    }
}
