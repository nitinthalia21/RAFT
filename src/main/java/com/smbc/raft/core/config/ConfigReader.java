package com.smbc.raft.core.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

public interface ConfigReader {
    Map<String, Object> readConfiguration(Path filePath) throws IOException;
}
