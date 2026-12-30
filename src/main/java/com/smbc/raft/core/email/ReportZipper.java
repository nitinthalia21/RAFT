package com.smbc.raft.core.email;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Packages explicit report files, or a legacy report directory, into a ZIP.
 */
public class ReportZipper {

    private ReportZipper() {
    }

    public static File zipFiles(List<Path> files, Path zipFile) throws IOException {
        Objects.requireNonNull(files, "files");
        if (files.isEmpty()) {
            throw new IllegalArgumentException("At least one report file is required");
        }
        Map<String, Path> entries = new LinkedHashMap<>();
        for (Path file : files) {
            Path source = Objects.requireNonNull(file, "report file").toAbsolutePath().normalize();
            String name = source.getFileName().toString();
            if (entries.putIfAbsent(name, source) != null) {
                throw new IllegalArgumentException("Duplicate ZIP entry name: " + name);
            }
        }
        return writeZip(entries, zipFile);
    }

    public static File zipPaths(List<Path> inputs, Path baseDirectory, Path zipFile) throws IOException {
        Path base = baseDirectory.toAbsolutePath().normalize();
        Path output = zipFile.toAbsolutePath().normalize();
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("At least one report path is required");
        }
        Map<String, Path> entries = new LinkedHashMap<>();
        for (Path input : inputs) {
            Path source = input.toAbsolutePath().normalize();
            if (!source.startsWith(base) || source.equals(base)) {
                throw new IllegalArgumentException("Report path must be below its archive base: " + source);
            }
            List<Path> files;
            if (Files.isDirectory(source)) {
                if (output.startsWith(source)) {
                    throw new IllegalArgumentException("Report ZIP must be outside archived directories");
                }
                try (Stream<Path> paths = Files.walk(source)) {
                    files = paths.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(Path::toString))
                            .collect(Collectors.toList());
                }
            } else {
                files = List.of(source);
            }
            for (Path file : files) {
                String name = base.relativize(file).toString().replace('\\', '/');
                if (entries.putIfAbsent(name, file) != null) {
                    throw new IllegalArgumentException("Duplicate ZIP entry name: " + name);
                }
            }
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("No report files found for the archive");
        }
        return writeZip(entries, output);
    }

    public static File zipDirectory(String sourceDirectory, String zipFileName) throws Exception {
        Path source = Path.of(sourceDirectory).toAbsolutePath().normalize();
        Path output = Path.of(zipFileName).toAbsolutePath().normalize();
        if (!Files.isDirectory(source) || !Files.isReadable(source)) {
            throw new IOException("Report directory is missing or unreadable: " + source);
        }
        List<Path> files;
        try (Stream<Path> paths = Files.walk(source)) {
            files = paths.filter(Files::isRegularFile)
                    .filter(path -> !path.equals(output))
                    .sorted(Comparator.comparing(Path::toString))
                    .collect(Collectors.toList());
        }
        Map<String, Path> entries = new LinkedHashMap<>();
        for (Path file : files) {
            entries.put(source.relativize(file).toString().replace('\\', '/'), file);
        }
        return writeZip(entries, output);
    }

    private static File writeZip(Map<String, Path> entries, Path zipFile) throws IOException {
        Path output = Objects.requireNonNull(zipFile, "zipFile").toAbsolutePath().normalize();
        for (Path source : entries.values()) {
            if (source.equals(output) || (Files.exists(output) && Files.isSameFile(source, output))) {
                throw new IllegalArgumentException("Report ZIP must not overwrite an input file: " + source);
            }
            if (!Files.isRegularFile(source) || !Files.isReadable(source)) {
                throw new IOException("Report file is missing or unreadable: " + source);
            }
        }
        Files.createDirectories(output.getParent());
        Path temporary = Files.createTempFile(output.getParent(), ".raft-email-", ".zip");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
                for (Map.Entry<String, Path> entry : entries.entrySet()) {
                    zip.putNextEntry(new ZipEntry(entry.getKey()));
                    Files.copy(entry.getValue(), zip);
                    zip.closeEntry();
                }
            }
            Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return output.toFile();
    }
}
