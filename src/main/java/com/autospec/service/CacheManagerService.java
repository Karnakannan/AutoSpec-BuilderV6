package com.autospec.service;

import com.autospec.config.AutoSpecProperties;
import com.autospec.model.FileAnalysisIR;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class CacheManagerService {

    private static final Logger log = LoggerFactory.getLogger(CacheManagerService.class);

    private final AutoSpecProperties properties;
    private final ObjectMapper objectMapper;

    public CacheManagerService(AutoSpecProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Map<String, String> loadManifest(String projectKey) {
        Path manifestFile = getProjectCacheDir(projectKey).resolve("manifest.json");
        if (!Files.exists(manifestFile)) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(manifestFile.toFile(), new TypeReference<>() {});
        } catch (IOException e) {
            log.warn("Failed to read cache manifest for {}: {}", projectKey, e.getMessage());
            return new HashMap<>();
        }
    }

    public void saveManifest(String projectKey, Map<String, String> manifest) {
        try {
            Path dir = getProjectCacheDir(projectKey);
            Files.createDirectories(dir);
            objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValue(dir.resolve("manifest.json").toFile(), manifest);
        } catch (IOException e) {
            log.warn("Failed to save cache manifest: {}", e.getMessage());
        }
    }

    public Optional<FileAnalysisIR> getCachedIR(String projectKey, String sha256) {
        Path irFile = getIrDir(projectKey).resolve(sha256 + ".json");
        if (!Files.exists(irFile)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(irFile.toFile(), FileAnalysisIR.class));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public void storeIR(String projectKey, FileAnalysisIR ir) {
        try {
            Path irDir = getIrDir(projectKey);
            Files.createDirectories(irDir);
            objectMapper.writeValue(irDir.resolve(ir.getSha256() + ".json").toFile(), ir);
        } catch (IOException e) {
            log.warn("Failed to store IR cache for {}: {}", ir.getFilePath(), e.getMessage());
        }
    }

    private Path getProjectCacheDir(String projectKey) {
        return properties.getCachePath().resolve(sanitize(projectKey));
    }

    private Path getIrDir(String projectKey) {
        return getProjectCacheDir(projectKey).resolve("ir");
    }

    private String sanitize(String input) {
        return input.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
