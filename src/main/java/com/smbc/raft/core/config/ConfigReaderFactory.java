package com.smbc.raft.core.config;

public class ConfigReaderFactory {

    public static ConfigReader getConfigReader(String fileName) {
        String fileExtension = getFileExtension(fileName).toLowerCase();
        switch (fileExtension) {
            case "json":
                return new JsonConfigReader();
            case "xml":
                return new XmlConfigReader();
            default:
                throw new IllegalArgumentException("Unsupported file format: " + fileExtension);
        }
    }

    private static String getFileExtension(String fileName) {
        int lastDotIndex = fileName.lastIndexOf('.');
        if (lastDotIndex == -1 || lastDotIndex == fileName.length() - 1) {
            throw new IllegalArgumentException("Invalid file name: " + fileName);
        }
        return fileName.substring(lastDotIndex + 1);
    }
}
