package com.autospec.controller;

import com.autospec.config.AntoraBootstrapConfig;
import com.autospec.config.AutoSpecProperties;
import com.autospec.model.BuildRequest;
import com.autospec.model.BuildResult;
import com.autospec.service.BuildOrchestratorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;

@RestController
@RequestMapping("/api/autospec")
public class BuildController {

    private final BuildOrchestratorService orchestrator;
    private final AntoraBootstrapConfig antoraBootstrap;
    private final AutoSpecProperties properties;

    public BuildController(
            BuildOrchestratorService orchestrator,
            AntoraBootstrapConfig antoraBootstrap,
            AutoSpecProperties properties) {
        this.orchestrator = orchestrator;
        this.antoraBootstrap = antoraBootstrap;
        this.properties = properties;
    }

    @PostMapping("/build")
    public ResponseEntity<BuildResult> triggerBuild(@Valid @RequestBody BuildRequest request) {
        return ResponseEntity.ok(orchestrator.executeBuild(request));
    }

    @GetMapping("/builds")
    public ResponseEntity<Collection<BuildResult>> listBuilds() {
        return ResponseEntity.ok(orchestrator.getAllBuilds());
    }

    @GetMapping("/status/{buildId}")
    public ResponseEntity<BuildResult> getStatus(@PathVariable String buildId) {
        BuildResult result = orchestrator.getBuild(buildId);
        return result == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(result);
    }

    @GetMapping(value = "/openapi/{buildId}.yaml", produces = "application/yaml")
    public ResponseEntity<String> getOpenApiYaml(@PathVariable String buildId) throws IOException {
        Path file = properties.getOutputPath().resolve(buildId).resolve("openapi.yaml");
        if (!Files.exists(file)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"openapi.yaml\"")
                .body(Files.readString(file));
    }

    @GetMapping(value = "/openapi/{buildId}.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getOpenApiJson(@PathVariable String buildId) throws IOException {
        Path file = properties.getOutputPath().resolve(buildId).resolve("openapi.json");
        if (!Files.exists(file)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"openapi.json\"")
                .body(Files.readString(file));
    }

    @GetMapping(value = "/routes/{buildId}.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getCamelRoutesJson(@PathVariable String buildId) throws IOException {
        Path file = properties.getOutputPath().resolve(buildId).resolve("camel-routes.json");
        if (!Files.exists(file)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"camel-routes.json\"")
                .body(Files.readString(file));
    }

    @GetMapping("/antora/status")
    public ResponseEntity<Map<String, Object>> getAntoraStatus() {
        return ResponseEntity.ok(Map.of(
                "ready", antoraBootstrap.isAntoraReady(),
                "message", antoraBootstrap.getStatusMessage(),
                "executable", antoraBootstrap.getAntoraExecutable().toString()
        ));
    }

    @PostMapping("/antora/install")
    public ResponseEntity<Map<String, Object>> installAntora() {
        boolean ok = antoraBootstrap.ensureAntoraInstalled();
        return ResponseEntity.ok(Map.of(
                "ready", ok,
                "message", antoraBootstrap.getStatusMessage()
        ));
    }
}
