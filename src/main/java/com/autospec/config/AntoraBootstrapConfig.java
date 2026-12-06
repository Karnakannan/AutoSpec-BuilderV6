package com.autospec.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Component
public class AntoraBootstrapConfig {

    private static final Logger log = LoggerFactory.getLogger(AntoraBootstrapConfig.class);
    private static final String BUNDLED_RUNTIME_RESOURCE = "antora-bundle/antora-runtime.zip";
    private static final String BUNDLED_UI_RESOURCE = "antora-bundle/ui-bundle.zip";

    private final AutoSpecProperties properties;
    private volatile boolean antoraReady = false;
    private volatile String statusMessage = "Not initialized";

    public AntoraBootstrapConfig(AutoSpecProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void initializeWorkspace() {
        try {
            Files.createDirectories(properties.getCachePath());
            Files.createDirectories(properties.getStagingPath());
            Files.createDirectories(properties.getOutputPath());
            Files.createDirectories(properties.getAntoraRuntimePath());

            // 1. Extract bundled UI bundle & Antora runtime from inside the fat JAR if present
            if (properties.getAntora().isBundledEnabled()) {
                extractBundledUiIfPresent();
                if (!hasCustomAntoraPath() && !isAntoraInstalled()) {
                    extractBundledRuntimeIfPresent();
                }
            }

            if (isAntoraInstalled()) {
                antoraReady = true;
                statusMessage = "Antora runtime ready at " + getAntoraExecutable();
                log.info(statusMessage);
            } else if (hasCustomAntoraPath()) {
                statusMessage = "Configured custom Antora path not found: " + properties.getAntora().getCustomAntoraPath();
                log.warn(statusMessage);
            } else if (properties.getAntora().isAutoDownload()) {
                log.info("Antora runtime not found locally or in JAR bundle. Scheduling automatic download...");
                Thread installer = new Thread(this::ensureAntoraInstalled, "antora-auto-installer");
                installer.setDaemon(true);
                installer.start();
            } else {
                statusMessage = "Antora not installed (auto-download disabled and no bundled runtime found).";
            }
        } catch (IOException e) {
            statusMessage = "Workspace initialization failed: " + e.getMessage();
            log.error(statusMessage, e);
        }
    }

    private void extractBundledRuntimeIfPresent() {
        ClassPathResource resource = new ClassPathResource(BUNDLED_RUNTIME_RESOURCE);
        if (!resource.exists()) {
            log.debug("No bundled Antora runtime found at classpath:{}", BUNDLED_RUNTIME_RESOURCE);
            return;
        }
        Path runtimeDir = properties.getAntoraRuntimePath();
        log.info("Extracting bundled Antora runtime from JAR into {}...", runtimeDir);
        try (InputStream is = resource.getInputStream();
             ZipInputStream zis = new ZipInputStream(is)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String normalizedName = entry.getName().replace('\\', '/');
                boolean isDir = entry.isDirectory() || normalizedName.endsWith("/");
                Path targetPath = runtimeDir.resolve(normalizedName).normalize();
                if (!targetPath.startsWith(runtimeDir)) {
                    throw new IOException("Blocked unsafe zip entry: " + entry.getName());
                }
                if (isDir) {
                    Files.createDirectories(targetPath);
                } else {
                    Files.createDirectories(targetPath.getParent());
                    Files.copy(zis, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
            log.info("Bundled Antora runtime extracted successfully.");
        } catch (IOException e) {
            log.error("Failed to extract bundled Antora runtime: {}", e.getMessage(), e);
        }
    }

    private void extractBundledUiIfPresent() {
        ClassPathResource resource = new ClassPathResource(BUNDLED_UI_RESOURCE);
        if (!resource.exists()) {
            return;
        }
        Path targetUiZip = getBundledUiBundlePath();
        if (Files.exists(targetUiZip)) {
            return;
        }
        try (InputStream is = resource.getInputStream()) {
            Files.createDirectories(targetUiZip.getParent());
            Files.copy(is, targetUiZip, StandardCopyOption.REPLACE_EXISTING);
            log.info("Extracted bundled Antora UI bundle to {}", targetUiZip);
        } catch (IOException e) {
            log.warn("Failed to extract bundled UI bundle: {}", e.getMessage());
        }
    }

    public Path getBundledUiBundlePath() {
        return properties.getAntoraRuntimePath().resolve("ui-bundle.zip");
    }

    public boolean hasExtractedBundledUi() {
        return Files.exists(getBundledUiBundlePath());
    }

    public synchronized boolean ensureAntoraInstalled() {
        if (isAntoraInstalled()) {
            antoraReady = true;
            statusMessage = "Antora runtime ready at " + getAntoraExecutable();
            return true;
        }

        if (hasCustomAntoraPath()) {
            statusMessage = "Custom Antora path does not exist: " + getAntoraExecutable();
            log.warn(statusMessage);
            return false;
        }

        if (properties.getAntora().isBundledEnabled()) {
            extractBundledRuntimeIfPresent();
            if (isAntoraInstalled()) {
                antoraReady = true;
                statusMessage = "Antora extracted from JAR bundle and ready at " + getAntoraExecutable();
                return true;
            }
        }

        Path runtimeDir = properties.getAntoraRuntimePath();
        String npmCmd = resolveNpmCommand();
        statusMessage = "Downloading Antora build engine...";

        try {
            Files.createDirectories(runtimeDir);
            if (!Files.exists(runtimeDir.resolve("package.json"))) {
                runCommand(runtimeDir, List.of(npmCmd, "init", "-y"), 60);
            }

            List<String> installCmd = List.of(
                    npmCmd, "install", "--no-audit", "--no-fund",
                    properties.getAntora().getCliPackage(),
                    properties.getAntora().getSiteGeneratorPackage()
            );
            int exitCode = runCommand(runtimeDir, installCmd, properties.getAntora().getInstallTimeoutSeconds());
            if (exitCode == 0 && isAntoraInstalled()) {
                antoraReady = true;
                statusMessage = "Antora downloaded and ready at " + getAntoraExecutable();
                log.info(statusMessage);
                return true;
            }
            statusMessage = "Antora installation exited with code " + exitCode + ". Ensure Node.js & npm are on PATH or bundle antora-runtime.zip.";
            log.warn(statusMessage);
            return false;
        } catch (Exception e) {
            statusMessage = "Antora auto-download failed: " + e.getMessage();
            log.warn(statusMessage);
            return false;
        }
    }

    public boolean hasCustomAntoraPath() {
        String custom = properties.getAntora().getCustomAntoraPath();
        return custom != null && !custom.isBlank();
    }

    public boolean isAntoraInstalled() {
        return Files.exists(getAntoraExecutable());
    }

    /**
     * Resolves the Antora entrypoint. Prefers the cross-OS JS CLI (node_modules/@antora/cli/bin/antora)
     * when available so a single bundled runtime works on both Windows and Linux.
     */
    public Path getAntoraExecutable() {
        boolean isWindows = isWindows();
        String binName = isWindows ? "antora.cmd" : "antora";

        if (hasCustomAntoraPath()) {
            Path custom = Paths.get(properties.getAntora().getCustomAntoraPath().trim()).toAbsolutePath().normalize();
            if (Files.isRegularFile(custom)) {
                return custom;
            }
            Path jsEntry = custom.resolve("node_modules").resolve("@antora").resolve("cli").resolve("bin").resolve("antora");
            if (Files.exists(jsEntry)) {
                return jsEntry;
            }
            Path directBin = custom.resolve(binName);
            if (Files.exists(directBin)) {
                return directBin;
            }
            Path nodeModulesBin = custom.resolve("node_modules").resolve(".bin").resolve(binName);
            if (Files.exists(nodeModulesBin)) {
                return nodeModulesBin;
            }
            return directBin;
        }

        Path jsEntry = properties.getAntoraRuntimePath()
                .resolve("node_modules")
                .resolve("@antora")
                .resolve("cli")
                .resolve("bin")
                .resolve("antora");
        if (Files.exists(jsEntry)) {
            return jsEntry;
        }

        return properties.getAntoraRuntimePath()
                .resolve("node_modules")
                .resolve(".bin")
                .resolve(binName);
    }

    /**
     * Builds the OS-safe command prefix to invoke Antora (uses `node <jsEntry>` for cross-OS bundles).
     */
    public List<String> buildAntoraCommandPrefix() {
        Path exec = getAntoraExecutable().toAbsolutePath();
        String normalized = exec.toString().replace("\\", "/");
        if (normalized.endsWith("@antora/cli/bin/antora")) {
            return List.of(resolveNodeCommand(), exec.toString());
        }
        return List.of(exec.toString());
    }

    public Optional<Path> resolveCustomNodeBinDir() {
        String customNode = properties.getAntora().getCustomNodePath();
        if (customNode == null || customNode.isBlank()) {
            return Optional.empty();
        }
        Path p = Paths.get(customNode.trim()).toAbsolutePath().normalize();
        if (Files.isRegularFile(p)) {
            return Optional.ofNullable(p.getParent());
        }
        if (Files.isDirectory(p.resolve("bin"))) {
            return Optional.of(p.resolve("bin"));
        }
        return Optional.of(p);
    }

    public void applyNodeEnvironment(ProcessBuilder pb) {
        resolveCustomNodeBinDir().ifPresent(nodeDir -> {
            Map<String, String> env = pb.environment();
            String pathKey = env.containsKey("Path") ? "Path" : "PATH";
            String existing = env.getOrDefault(pathKey, "");
            env.put(pathKey, nodeDir.toString() + File.pathSeparator + existing);
        });
    }

    public boolean isAntoraReady() {
        return antoraReady || isAntoraInstalled();
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    private String resolveNodeCommand() {
        String nodeBin = isWindows() ? "node.exe" : "node";
        Optional<Path> customNodeDir = resolveCustomNodeBinDir();
        if (customNodeDir.isPresent()) {
            Path candidate = customNodeDir.get().resolve(nodeBin);
            if (Files.exists(candidate)) {
                return candidate.toString();
            }
        }
        return properties.getAntora().getNodeCommand();
    }

    private String resolveNpmCommand() {
        String npmBin = isWindows() ? "npm.cmd" : "npm";
        Optional<Path> customNodeDir = resolveCustomNodeBinDir();
        if (customNodeDir.isPresent()) {
            Path candidate = customNodeDir.get().resolve(npmBin);
            if (Files.exists(candidate)) {
                return candidate.toString();
            }
        }
        String configured = properties.getAntora().getNpmCommand();
        if (isWindows() && "npm".equalsIgnoreCase(configured)) {
            return "npm.cmd";
        }
        return configured;
    }

    private boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    private int runCommand(Path workingDir, List<String> command, int timeoutSeconds)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(new ArrayList<>(command));
        pb.directory(workingDir.toFile());
        applyNodeEnvironment(pb);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.trace("[antora-setup] {}", line);
            }
        }

        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            return -1;
        }
        return process.exitValue();
    }
}
