package com.autospec.service;

import com.autospec.config.AutoSpecProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class IngestionService {

    private final AutoSpecProperties properties;

    public enum FileType {
        JAVA, JAR, YAML, PROPERTIES, XML, JSON, OTHER
    }

    public record ScannedFile(Path path, FileType type, String sha256) {}

    public IngestionService(AutoSpecProperties properties) {
        this.properties = properties;
    }

    public List<ScannedFile> scanFolders(List<String> folderPaths) throws IOException {
        List<ScannedFile> scanned = new ArrayList<>();
        Set<String> ignored = Set.copyOf(properties.getIgnoredDirectories());

        List<String> normalizedFolders = new ArrayList<>();
        if (folderPaths != null) {
            for (String entry : folderPaths) {
                if (entry == null || entry.isBlank()) continue;
                for (String part : entry.split("[\\r\\n,]+")) {
                    String cleaned = part.trim().replaceAll("^\"|\"$", "");
                    if (!cleaned.isEmpty()) {
                        normalizedFolders.add(cleaned);
                    }
                }
            }
        }

        if (normalizedFolders.isEmpty()) {
            throw new IOException("No valid source folders provided.");
        }

        for (String folder : normalizedFolders) {
            Path root = Paths.get(folder).toAbsolutePath().normalize();
            if (!Files.exists(root)) {
                throw new IOException("Source folder does not exist: " + root);
            }

            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    Path name = dir.getFileName();
                    if (name != null && ignored.contains(name.toString())) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    FileType type = classify(file);
                    if (type != FileType.OTHER) {
                        scanned.add(new ScannedFile(file, type, computeSha256(file)));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return scanned;
    }

    public FileType classify(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".java")) return FileType.JAVA;
        if (name.endsWith(".jar")) return FileType.JAR;
        if (name.endsWith(".yml") || name.endsWith(".yaml")) return FileType.YAML;
        if (name.endsWith(".properties")) return FileType.PROPERTIES;
        if (name.endsWith(".xml")) return FileType.XML;
        if (name.endsWith(".json")) return FileType.JSON;
        return FileType.OTHER;
    }

    public String computeSha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream is = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = is.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            throw new IOException("Failed to hash file: " + file, e);
        }
    }
}
