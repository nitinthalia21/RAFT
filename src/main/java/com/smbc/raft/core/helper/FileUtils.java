package com.smbc.raft.core.helper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Common file system helper operations used across the framework.
 */
public class FileUtils {

    public static String readFile(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    public static boolean exists(Path path) {
        return Files.exists(path);
    }

    /**
     * Writes {@code content} to {@code file}, creating parent directories if required
     * and overwriting any existing content.
     */
    public static void write(File file, String content) {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                Files.createDirectories(parent.toPath());
            }
            Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new RuntimeException("Unable to write file: " + file.getAbsolutePath(), e);
        }
    }

    /**
     * Deletes {@code file} if it exists; silently no-ops otherwise.
     */
    public static void delete(File file) {
        if (file != null && file.exists() && !file.delete()) {
            throw new RuntimeException("Unable to delete file: " + file.getAbsolutePath());
        }
    }

    /**
     * Creates {@code path} as a directory, including any missing parent directories.
     * Called by {@code TestDataManager} — not shown in any screenshot yet, so this is
     * a placeholder to keep that class compiling.
     */
    public void createDirectory(String path) {
        try {
            Files.createDirectories(Path.of(path));
        } catch (IOException e) {
            throw new RuntimeException("Unable to create directory: " + path, e);
        }
    }

    /**
     * Creates the file at {@code path} with {@code content}, creating parent directories
     * if required. Called by {@code TestDataManager} — not shown in any screenshot yet, so
     * this is a placeholder to keep that class compiling.
     */
    public void createFile(String path, String content) {
        write(new File(path), content);
    }

    /**
     * Creates {@code fileName} under directory {@code dirPath} with {@code content}.
     * Called by {@code TestDataManager} — not shown in any screenshot yet, so this is a
     * placeholder to keep that class compiling.
     */
    public void createFileWithName(String dirPath, String fileName, String content) {
        createDirectory(dirPath);
        write(new File(Path.of(dirPath, fileName).toString()), content);
    }

    /**
     * Reads the content of the file at {@code path}. Called by {@code TestDataManager} —
     * not shown in any screenshot yet, so this is a placeholder to keep that class compiling.
     */
    public String getFileContent(String path) {
        try {
            return readFile(Path.of(path));
        } catch (IOException e) {
            throw new RuntimeException("Unable to read file: " + path, e);
        }
    }
}
