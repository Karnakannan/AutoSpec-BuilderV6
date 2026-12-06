package com.autospec.service;

import com.autospec.config.AutoSpecProperties;
import org.benf.cfr.reader.api.CfrDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class JarDecompilerService {

    private static final Logger log = LoggerFactory.getLogger(JarDecompilerService.class);

    private final AutoSpecProperties properties;

    public JarDecompilerService(AutoSpecProperties properties) {
        this.properties = properties;
    }

    /**
     * Decompiles a JAR library into readable Java/text files inside the local staging workspace.
     */
    public List<Path> decompileJar(String projectKey, Path jarPath, String sha256) throws IOException {
        String jarName = jarPath.getFileName().toString().replace(".jar", "");
        Path targetDir = properties.getStagingPath()
                .resolve(projectKey.replaceAll("[^a-zA-Z0-9._-]", "_"))
                .resolve("decompiled")
                .resolve(jarName + "-" + sha256.substring(0, 8));

        if (!Files.exists(targetDir) || isEmptyDir(targetDir)) {
            Files.createDirectories(targetDir);
            Map<String, String> options = new HashMap<>();
            options.put("outputdir", targetDir.toAbsolutePath().toString());
            options.put("silent", "true");
            options.put("comments", "false");

            log.info("Decompiling JAR {} into {}", jarPath.getFileName(), targetDir);
            CfrDriver driver = new CfrDriver.Builder()
                    .withOptions(options)
                    .build();
            driver.analyse(List.of(jarPath.toAbsolutePath().toString()));
        } else {
            log.info("Reusing cached decompiled sources for JAR {}", jarPath.getFileName());
        }

        List<Path> decompiledFiles = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(targetDir)) {
            walk.filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(".java") || p.toString().endsWith(".txt"))
                .forEach(decompiledFiles::add);
        }
        return decompiledFiles;
    }

    private boolean isEmptyDir(Path dir) throws IOException {
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.findFirst().isEmpty();
        }
    }
}
