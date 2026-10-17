package com.smbc.raft.core.helper;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;

public class FileUtils {

    public void createDirectory(String path) {
        File theDir = new File(path);
        if (!theDir.exists()) {
            theDir.mkdirs();
        }
    }

    public void createFile(String path, String content) {
        File file = new File(path);
        String name = file.getName();
        String dir = file.getParent();
        createFileWithName(dir, name, content);
    }

    public void createFileWithName(String path, String name, String content) {
        if (name.contains("/")) {
            String[] parts = name.split("/");
            path = path + "/" + parts[0];
            name = parts[1]; // In case we have part of file path in name.
        } else if (name.contains("\\")) {
            String[] parts = name.split("\\\\");
            path = path + "/" + parts[0];
            name = parts[1]; // In case we have part of file path in name
        }
        File theDir = new File(path);
        if (!theDir.exists()) {
            theDir.mkdirs();
        }
        Path file = Paths.get(path, name);
        try {
            System.out.println("Created file " + file);
            Files.write(file, Collections.singleton(content), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public String getFileContent(String filePath) {
        Path path = Paths.get(filePath);
        String content = null;
        try {
            content = Files.readString(path);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return content;
    }


    /**
     * Finds the first file in the given directory that was modified within the last specified number of minutes.
     *
     * @param dirPath    Directory to search in.
     * @param minutesOld Time threshold in minutes for file modification.
     * @return Name of the matching file, or null if none found.
     */
    public String findFileWithAge(String dirPath, int minutesOld) {

        Path dir = Paths.get(dirPath);
        Instant cutoff = Instant.now().minus(minutesOld, ChronoUnit.MINUTES);
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                BasicFileAttributes attrs = Files.readAttributes(entry, BasicFileAttributes.class);
                Instant modifiedTime = attrs.lastModifiedTime().toInstant();
                if (modifiedTime.isAfter(cutoff) && !(entry.getFileName().toString().equals("TestData.json"))) {
                    return entry.toString();
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return "";
    }
}
