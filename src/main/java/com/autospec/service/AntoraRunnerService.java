package com.autospec.service;

import com.autospec.config.AntoraBootstrapConfig;
import com.autospec.config.AutoSpecProperties;
import com.autospec.model.BuildResult;
import com.autospec.model.CamelRouteInfo;
import com.autospec.model.EndpointInfo;
import com.autospec.model.ProjectModel;
import com.autospec.model.ValidationIssue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class AntoraRunnerService {

    private static final Logger log = LoggerFactory.getLogger(AntoraRunnerService.class);

    private final AutoSpecProperties properties;
    private final AntoraBootstrapConfig antoraBootstrap;

    public AntoraRunnerService(AutoSpecProperties properties, AntoraBootstrapConfig antoraBootstrap) {
        this.properties = properties;
        this.antoraBootstrap = antoraBootstrap;
    }

    public boolean generateAndBuildSite(String buildId, ProjectModel model, BuildResult result, Path buildOutputDir) {
        Path docsRepoDir = properties.getStagingPath().resolve("antora-src-" + buildId);
        Path moduleDir = docsRepoDir.resolve("modules/ROOT");
        Path pagesDir = moduleDir.resolve("pages");
        Path siteOutputDir = buildOutputDir.resolve("site");

        try {
            Files.createDirectories(pagesDir);
            Files.createDirectories(siteOutputDir);

            // 1. Write antora.yml
            String componentName = model.getProjectName().toLowerCase().replaceAll("[^a-z0-9-]", "-");
            Files.writeString(docsRepoDir.resolve("antora.yml"), """
                    name: %s
                    title: %s Technical Specification
                    version: '1.0'
                    nav:
                      - modules/ROOT/nav.adoc
                    """.formatted(componentName, model.getProjectName()));

            // 2. Write nav.adoc
            StringBuilder navBuilder = new StringBuilder("""
                    * xref:index.adoc[Overview]
                    * xref:diagrams.adoc[Class & Data Flow Diagrams]
                    * xref:api-spec.adoc[REST API & OpenAPI]
                    * xref:configurations.adoc[Configurations & Properties]
                    * xref:decompiled-jars.adoc[Decompiled JAR Libraries]
                    """);
            if (!model.getCamelRoutes().isEmpty()) {
                navBuilder.append("* xref:camel-routes.adoc[Apache Camel Routes]\n");
            }
            Files.writeString(moduleDir.resolve("nav.adoc"), navBuilder.toString());

            // 3. Write AsciiDoc pages
            Files.writeString(pagesDir.resolve("index.adoc"), buildOverviewAdoc(model, result));
            Files.writeString(pagesDir.resolve("diagrams.adoc"), buildDiagramsAdoc(result));
            Files.writeString(pagesDir.resolve("api-spec.adoc"), buildApiSpecAdoc(model));
            Files.writeString(pagesDir.resolve("configurations.adoc"), buildConfigAdoc(model));
            Files.writeString(pagesDir.resolve("decompiled-jars.adoc"), buildJarsAdoc(model));
            if (!model.getCamelRoutes().isEmpty()) {
                Files.writeString(pagesDir.resolve("camel-routes.adoc"), buildCamelRoutesAdoc(model));
            }

            // 4. Initialize a local Git repository (Antora reads content from Git trees)
            initLocalGitRepo(docsRepoDir);

            // 5. Write antora-playbook.yml
            String resolvedUiBundleUrl = resolveUiBundleUrl(properties.getAntora().getUiBundleUrl());
            boolean isRemoteUi = resolvedUiBundleUrl.startsWith("http://") || resolvedUiBundleUrl.startsWith("https://");
            boolean useSnapshot = isRemoteUi && properties.getAntora().isUiBundleSnapshot();

            Path playbookPath = docsRepoDir.resolve("antora-playbook.yml");
            Files.writeString(playbookPath, """
                    site:
                      title: %s — AutoSpec Docs
                      start_page: %s::index.adoc
                    content:
                      sources:
                        - url: %s
                          branches: HEAD
                    ui:
                      bundle:
                        url: %s
                        snapshot: %s
                    output:
                      dir: %s
                    """.formatted(
                    model.getProjectName(),
                    componentName,
                    docsRepoDir.toAbsolutePath().toString().replace("\\", "/"),
                    resolvedUiBundleUrl,
                    useSnapshot,
                    siteOutputDir.toAbsolutePath().toString().replace("\\", "/")
            ));

            // 6. Execute Antora CLI if ready
            if (!antoraBootstrap.isAntoraReady() && properties.getAntora().isAutoDownload()) {
                result.addLog("Antora not yet ready; attempting on-demand download...");
                antoraBootstrap.ensureAntoraInstalled();
            }

            if (!antoraBootstrap.isAntoraReady()) {
                result.getValidationIssues().add(new ValidationIssue(
                        "WARNING", "ANTORA",
                        "Antora CLI is unavailable (" + antoraBootstrap.getStatusMessage() + "). AsciiDoc sources were generated at " + docsRepoDir,
                        "antora-playbook.yml"
                ));
                return false;
            }

            List<String> cmd = new ArrayList<>();
            cmd.addAll(antoraBootstrap.buildAntoraCommandPrefix());
            String antoraLogLevel = properties.getAntora().getLogLevel();
            if (antoraLogLevel != null && !antoraLogLevel.isBlank()) {
                cmd.add("--log-level=" + antoraLogLevel.trim());
            }
            String antoraLogFormat = properties.getAntora().getLogFormat();
            if (antoraLogFormat != null && !antoraLogFormat.isBlank()) {
                cmd.add("--log-format=" + antoraLogFormat.trim());
            }
            if (properties.getAntora().isStacktrace()) {
                cmd.add("--stacktrace");
            }
            cmd.add(playbookPath.toAbsolutePath().toString());
            log.trace("[antora] Executing command: {}", String.join(" ", cmd));
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.directory(docsRepoDir.toFile());
            antoraBootstrap.applyNodeEnvironment(pb);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            StringBuilder output = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    output.append(line).append("\n");
                    log.trace("[antora] {}", line);
                    result.addLog("[antora] " + line);
                }
            }

            boolean finished = process.waitFor(properties.getAntora().getBuildTimeoutSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                result.getValidationIssues().add(new ValidationIssue("ERROR", "ANTORA", "Antora build timed out", "antora-playbook.yml"));
                return false;
            }

            if (process.exitValue() == 0) {
                result.addLog("Antora static documentation site compiled successfully.");
                return true;
            } else {
                result.getValidationIssues().add(new ValidationIssue(
                        "WARNING", "ANTORA",
                        "Antora exited with code " + process.exitValue() + ": " + output.toString().trim(),
                        "antora-playbook.yml"
                ));
                return false;
            }
        } catch (Exception e) {
            log.warn("Antora build step failed: {}", e.getMessage());
            result.getValidationIssues().add(new ValidationIssue("WARNING", "ANTORA", "Antora build error: " + e.getMessage(), "antora"));
            return false;
        }
    }

    private String resolveUiBundleUrl(String configuredUrl) {
        String defaultRemote = "https://gitlab.com/antora/antora-ui-default/-/jobs/artifacts/HEAD/raw/build/ui-bundle.zip?job=bundle-stable";
        boolean isDefaultOrBlank = configuredUrl == null || configuredUrl.isBlank() || defaultRemote.equals(configuredUrl.trim());
        if (isDefaultOrBlank && antoraBootstrap.hasExtractedBundledUi()) {
            return antoraBootstrap.getBundledUiBundlePath().toAbsolutePath().normalize().toString().replace("\\", "/");
        }
        if (configuredUrl == null || configuredUrl.isBlank()) {
            return defaultRemote;
        }
        String trimmed = configuredUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return Path.of(trimmed).toAbsolutePath().normalize().toString().replace("\\", "/");
    }

    private void initLocalGitRepo(Path repoDir) throws IOException, InterruptedException {
        String git = properties.getAntora().getGitCommand();
        runGit(repoDir, List.of(git, "init"));
        runGit(repoDir, List.of(git, "add", "."));
        runGit(repoDir, List.of(git, "-c", "user.name=AutoSpec", "-c", "user.email=autospec@local", "commit", "-m", "AutoSpec generated AsciiDoc"));
    }

    private void runGit(Path dir, List<String> cmd) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(new ArrayList<>(cmd));
        pb.directory(dir.toFile());
        pb.redirectErrorStream(true);
        Process p = pb.start();
        p.waitFor(30, TimeUnit.SECONDS);
    }

    private String buildOverviewAdoc(ProjectModel model, BuildResult result) {
        return """
                = %s Technical Specification

                Generated automatically by *AutoSpec Generator*.

                == Build Summary
                * *Classes Analyzed:* %d
                * *REST Endpoints Discovered:* %d
                * *Configuration Entries Extracted:* %d
                * *Decompiled JAR Libraries:* %d
                * *Incremental Cache Hits / Misses:* %d / %d
                """.formatted(
                model.getProjectName(),
                model.getClasses().size(),
                model.getEndpoints().size(),
                model.getConfigs().size(),
                model.getDecompiledJars().size(),
                result.getCacheHits(),
                result.getCacheMisses()
        );
    }

    private String buildDiagramsAdoc(BuildResult result) {
        return """
                = Architecture & Data Flow Diagrams

                == Full Class Diagram (Mermaid)
                [source,mermaid]
                ----
                %s
                ----

                == Comprehensive Data Flow Diagram (Mermaid)
                [source,mermaid]
                ----
                %s
                ----
                """.formatted(result.getMermaidClassDiagram(), result.getMermaidDataFlowDiagram());
    }

    private String buildApiSpecAdoc(ProjectModel model) {
        StringBuilder sb = new StringBuilder("= REST API Specification\n\n");
        if (model.getEndpoints().isEmpty()) {
            sb.append("No Spring REST endpoints were detected in the scanned repositories.\n");
            return sb.toString();
        }
        sb.append("|===\n| Method | Path | Controller | Response Type\n\n");
        for (EndpointInfo ep : model.getEndpoints()) {
            sb.append("| `").append(ep.getHttpMethod()).append("` ")
              .append("| `").append(ep.getPath()).append("` ")
              .append("| ").append(ep.getControllerClass()).append(" ")
              .append("| `").append(ep.getResponseType()).append("`\n");
        }
        sb.append("|===\n");
        return sb.toString();
    }

    private String buildConfigAdoc(ProjectModel model) {
        StringBuilder sb = new StringBuilder("= Configurations & YAML Properties\n\n");
        if (model.getConfigs().isEmpty()) {
            sb.append("No configuration files were detected.\n");
            return sb.toString();
        }
        sb.append("|===\n| Category | Format | Key | Value\n\n");
        model.getConfigs().stream().limit(250).forEach(c ->
                sb.append("| ").append(c.getCategory())
                  .append(" | ").append(c.getFormat())
                  .append(" | `").append(c.getKey()).append("`")
                  .append(" | `").append(c.getValue()).append("`\n"));
        sb.append("|===\n");
        return sb.toString();
    }

    private String buildCamelRoutesAdoc(ProjectModel model) {
        StringBuilder sb = new StringBuilder("= Apache Camel Routes\n\n");
        sb.append("|===\n| Route ID | Context | DSL | From URI | To URIs | Resolved Chain | Error Handling | External Systems\n\n");
        for (CamelRouteInfo r : model.getCamelRoutes()) {
            String from = r.getResolvedFromUri() != null ? r.getResolvedFromUri() : (r.getFromUri() == null ? "" : r.getFromUri());
            List<String> tos = !r.getResolvedToUris().isEmpty() ? r.getResolvedToUris() : r.getToUris();
            sb.append("| `").append(r.getRouteId()).append("` ")
              .append("| ").append(r.getRouteContextId() == null ? "-" : r.getRouteContextId()).append(" ")
              .append("| ").append(r.getDslType()).append(" ")
              .append("| `").append(from).append("` ")
              .append("| `").append(String.join(", ", tos)).append("` ")
              .append("| ").append(r.getResolvedChain().isEmpty() ? "-" : String.join(" -> ", r.getResolvedChain())).append(" ")
              .append("| ").append(r.getErrorHandlers().isEmpty() ? "-" : String.join("; ", r.getErrorHandlers())).append(" ")
              .append("| ").append(r.getExternalSystems().isEmpty() ? "Internal" : String.join(", ", r.getExternalSystems())).append("\n");
        }
        sb.append("|===\n");
        return sb.toString();
    }

    private String buildJarsAdoc(ProjectModel model) {
        StringBuilder sb = new StringBuilder("= Decompiled JAR Libraries\n\n");
        if (model.getDecompiledJars().isEmpty()) {
            sb.append("No JAR libraries were decompiled in this build.\n");
        } else {
            for (String jar : model.getDecompiledJars()) {
                sb.append("* `").append(jar).append("`\n");
            }
        }
        return sb.toString();
    }
}
