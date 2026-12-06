package com.autospec.service;

import com.autospec.config.AutoSpecProperties;
import com.autospec.model.BuildRequest;
import com.autospec.model.BuildResult;
import com.autospec.model.FileAnalysisIR;
import com.autospec.model.ProjectModel;
import com.autospec.model.ValidationIssue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class BuildOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(BuildOrchestratorService.class);

    private final AutoSpecProperties properties;
    private final IngestionService ingestionService;
    private final CacheManagerService cacheManager;
    private final JarDecompilerService jarDecompiler;
    private final ConfigAnalyzerService configAnalyzer;
    private final CodeAnalyzerService codeAnalyzer;
    private final DiagramGeneratorService diagramGenerator;
    private final OpenApiGeneratorService openApiGenerator;
    private final ValidationService validationService;
    private final AntoraRunnerService antoraRunner;
    private final CamelRouteReportService camelRouteReportService;
    private final CamelRouteAnalyzerService camelRouteAnalyzer;

    private final Map<String, BuildResult> buildHistory = new ConcurrentHashMap<>();

    public BuildOrchestratorService(
            AutoSpecProperties properties,
            IngestionService ingestionService,
            CacheManagerService cacheManager,
            JarDecompilerService jarDecompiler,
            ConfigAnalyzerService configAnalyzer,
            CodeAnalyzerService codeAnalyzer,
            DiagramGeneratorService diagramGenerator,
            OpenApiGeneratorService openApiGenerator,
            ValidationService validationService,
            AntoraRunnerService antoraRunner,
            CamelRouteReportService camelRouteReportService,
            CamelRouteAnalyzerService camelRouteAnalyzer) {
        this.properties = properties;
        this.ingestionService = ingestionService;
        this.cacheManager = cacheManager;
        this.jarDecompiler = jarDecompiler;
        this.configAnalyzer = configAnalyzer;
        this.codeAnalyzer = codeAnalyzer;
        this.diagramGenerator = diagramGenerator;
        this.openApiGenerator = openApiGenerator;
        this.validationService = validationService;
        this.antoraRunner = antoraRunner;
        this.camelRouteReportService = camelRouteReportService;
        this.camelRouteAnalyzer = camelRouteAnalyzer;
    }

    public BuildResult executeBuild(BuildRequest request) {
        String buildId = UUID.randomUUID().toString().substring(0, 8);
        BuildResult result = new BuildResult();
        result.setBuildId(buildId);
        result.setProjectName(request.getProjectName());
        result.setStatus("RUNNING");
        result.setStartedAt(Instant.now());
        buildHistory.put(buildId, result);

        long startMs = System.currentTimeMillis();
        ProjectModel model = new ProjectModel();
        model.setProjectName(request.getProjectName());

        try {
            traceLog(result, "Scanning multi-folder repositories: " + request.getSourceFolders());
            List<IngestionService.ScannedFile> scannedFiles = ingestionService.scanFolders(request.getSourceFolders());
            result.setTotalFilesScanned(scannedFiles.size());
            traceLog(result, "Discovered " + scannedFiles.size() + " analyzable files.");

            Map<String, String> previousManifest = request.isForceRebuild()
                    ? new ConcurrentHashMap<>()
                    : cacheManager.loadManifest(request.getProjectName());
            Map<String, String> updatedManifest = new ConcurrentHashMap<>();

            int hits = 0;
            int misses = 0;
            int jarsDecompiled = 0;

            for (IngestionService.ScannedFile file : scannedFiles) {
                String pathKey = file.path().toString();
                updatedManifest.put(pathKey, file.sha256());

                if (file.type() == IngestionService.FileType.JAR) {
                    if (request.isDecompileJars()) {
                        traceLog(result, "Decompiling JAR library: " + file.path().getFileName());
                        List<Path> decompiled = jarDecompiler.decompileJar(request.getProjectName(), file.path(), file.sha256());
                        model.getDecompiledJars().add(file.path().getFileName().toString() + " (" + decompiled.size() + " files)");
                        jarsDecompiled++;
                        for (Path decFile : decompiled) {
                            if (decFile.toString().endsWith(".java")) {
                                FileAnalysisIR jarIr = codeAnalyzer.analyzeJavaFile(decFile, file.sha256(), true);
                                mergeIR(model, jarIr);
                            }
                        }
                    }
                    continue;
                }

                boolean unchanged = !request.isForceRebuild() && file.sha256().equals(previousManifest.get(pathKey));
                Optional<FileAnalysisIR> cached = unchanged
                        ? cacheManager.getCachedIR(request.getProjectName(), file.sha256())
                        : Optional.empty();

                if (cached.isPresent()) {
                    hits++;
                    mergeIR(model, cached.get());
                } else {
                    misses++;
                    FileAnalysisIR freshIr = switch (file.type()) {
                        case JAVA -> codeAnalyzer.analyzeJavaFile(file.path(), file.sha256(), false);
                        case YAML, PROPERTIES, XML, JSON -> configAnalyzer.analyzeConfig(file);
                        default -> new FileAnalysisIR();
                    };
                    cacheManager.storeIR(request.getProjectName(), freshIr);
                    mergeIR(model, freshIr);
                }
            }

            cacheManager.saveManifest(request.getProjectName(), updatedManifest);
            result.setCacheHits(hits);
            result.setCacheMisses(misses);
            result.setJarsDecompiled(jarsDecompiled);
            result.setClassesAnalyzed(model.getClasses().size());
            result.setEndpointsDiscovered(model.getEndpoints().size());
            result.setConfigEntriesExtracted(model.getConfigs().size());
            camelRouteAnalyzer.enrichAndResolveRoutes(model);
            result.setCamelRoutesDiscovered(model.getCamelRoutes().size());
            result.setCamelRoutes(model.getCamelRoutes());
            traceLog(result, "Incremental analysis complete. Cache hits=" + hits + ", misses=" + misses);

            Path buildOutputDir = properties.getOutputPath().resolve(buildId);
            Files.createDirectories(buildOutputDir);

            String mermaidClass = diagramGenerator.generateMermaidClassDiagram(model);
            String plantUmlClass = diagramGenerator.generatePlantUmlClassDiagram(model);
            String mermaidFlow = diagramGenerator.generateMermaidDataFlowDiagram(model);
            String plantUmlFlow = diagramGenerator.generatePlantUmlDataFlowDiagram(model);

            result.setMermaidClassDiagram(mermaidClass);
            result.setPlantUmlClassDiagram(plantUmlClass);
            result.setMermaidDataFlowDiagram(mermaidFlow);
            result.setPlantUmlDataFlowDiagram(plantUmlFlow);

            Files.writeString(buildOutputDir.resolve("class-diagram.mmd"), mermaidClass);
            Files.writeString(buildOutputDir.resolve("class-diagram.puml"), plantUmlClass);
            Files.writeString(buildOutputDir.resolve("data-flow.mmd"), mermaidFlow);
            Files.writeString(buildOutputDir.resolve("data-flow.puml"), plantUmlFlow);
            traceLog(result, "Generated full Class Diagrams and Data Flow Diagrams.");

            OpenApiGeneratorService.OpenApiOutputs openApi = openApiGenerator.generateAndWrite(model, buildOutputDir);
            result.getArtifactUrls().put("openapiYaml", "/api/autospec/openapi/" + buildId + ".yaml");
            result.getArtifactUrls().put("openapiJson", "/api/autospec/openapi/" + buildId + ".json");
            traceLog(result, "Generated OpenAPI 3.0 YAML and JSON specifications.");

            if (!model.getCamelRoutes().isEmpty()) {
                camelRouteReportService.generateAndWrite(model, buildOutputDir);
                result.getArtifactUrls().put("camelRoutesJson", "/api/autospec/routes/" + buildId + ".json");
                result.getArtifactUrls().put("camelRoutesHtml", "/output/" + buildId + "/camel-routes.html");
                traceLog(result, "Detected " + model.getCamelRoutes().size() + " Apache Camel route(s). Generated camel-routes.json and camel-routes.html.");
            }

            List<ValidationIssue> issues = validationService.validateAll(
                    openApi.yaml(), openApi.json(), mermaidClass, mermaidFlow, plantUmlClass, plantUmlFlow
            );
            result.getValidationIssues().addAll(issues);
            traceLog(result, "Validation completed with " + issues.size() + " finding(s).");

            if (request.isRunAntora()) {
                traceLog(result, "Building AsciiDoc & Antora documentation site...");
                boolean antoraOk = antoraRunner.generateAndBuildSite(buildId, model, result, buildOutputDir);
                if (antoraOk) {
                    result.getArtifactUrls().put("antoraSite", "/output/" + buildId + "/site/index.html");
                }
            }

            boolean hasErrors = result.getValidationIssues().stream().anyMatch(i -> "ERROR".equals(i.getSeverity()));
            boolean hasWarnings = result.getValidationIssues().stream().anyMatch(i -> "WARNING".equals(i.getSeverity()));
            result.setStatus(hasErrors ? "FAILED" : (hasWarnings ? "COMPLETED_WITH_WARNINGS" : "COMPLETED"));

        } catch (Exception e) {
            result.setStatus("FAILED");
            traceLog(result, "Pipeline failed: " + e.getMessage());
            result.getValidationIssues().add(new ValidationIssue("ERROR", "PIPELINE", e.getMessage(), "orchestrator"));
        } finally {
            result.setCompletedAt(Instant.now());
            result.setDurationMs(System.currentTimeMillis() - startMs);
        }
        return result;
    }

    public BuildResult getBuild(String buildId) {
        return buildHistory.get(buildId);
    }

    public Collection<BuildResult> getAllBuilds() {
        return new ArrayList<>(buildHistory.values());
    }

    private void traceLog(BuildResult result, String message) {
        log.trace("[build:{}] {}", result.getBuildId(), message);
        result.addLog(message);
    }

    private void mergeIR(ProjectModel model, FileAnalysisIR ir) {
        if (ir.getClasses() != null) model.getClasses().addAll(ir.getClasses());
        if (ir.getEndpoints() != null) model.getEndpoints().addAll(ir.getEndpoints());
        if (ir.getFlowEdges() != null) model.getFlowEdges().addAll(ir.getFlowEdges());
        if (ir.getConfigEntries() != null) model.getConfigs().addAll(ir.getConfigEntries());
        if (ir.getCamelRoutes() != null) model.getCamelRoutes().addAll(ir.getCamelRoutes());
    }
}
