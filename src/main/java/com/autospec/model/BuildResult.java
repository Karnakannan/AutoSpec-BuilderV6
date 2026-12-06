package com.autospec.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BuildResult {
    private String buildId;
    private String projectName;
    private String status;
    private Instant startedAt;
    private Instant completedAt;
    private long durationMs;

    private int totalFilesScanned;
    private int cacheHits;
    private int cacheMisses;
    private int jarsDecompiled;
    private int classesAnalyzed;
    private int endpointsDiscovered;
    private int configEntriesExtracted;
    private int camelRoutesDiscovered;

    private String mermaidClassDiagram;
    private String plantUmlClassDiagram;
    private String mermaidDataFlowDiagram;
    private String plantUmlDataFlowDiagram;

    private Map<String, String> artifactUrls = new LinkedHashMap<>();
    private List<ValidationIssue> validationIssues = new ArrayList<>();
    private List<CamelRouteInfo> camelRoutes = new ArrayList<>();
    private List<String> logs = new ArrayList<>();

    public void addLog(String message) {
        logs.add("[" + Instant.now() + "] " + message);
    }

    public String getBuildId() { return buildId; }
    public void setBuildId(String buildId) { this.buildId = buildId; }
    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    public int getTotalFilesScanned() { return totalFilesScanned; }
    public void setTotalFilesScanned(int totalFilesScanned) { this.totalFilesScanned = totalFilesScanned; }
    public int getCacheHits() { return cacheHits; }
    public void setCacheHits(int cacheHits) { this.cacheHits = cacheHits; }
    public int getCacheMisses() { return cacheMisses; }
    public void setCacheMisses(int cacheMisses) { this.cacheMisses = cacheMisses; }
    public int getJarsDecompiled() { return jarsDecompiled; }
    public void setJarsDecompiled(int jarsDecompiled) { this.jarsDecompiled = jarsDecompiled; }
    public int getClassesAnalyzed() { return classesAnalyzed; }
    public void setClassesAnalyzed(int classesAnalyzed) { this.classesAnalyzed = classesAnalyzed; }
    public int getEndpointsDiscovered() { return endpointsDiscovered; }
    public void setEndpointsDiscovered(int endpointsDiscovered) { this.endpointsDiscovered = endpointsDiscovered; }
    public int getConfigEntriesExtracted() { return configEntriesExtracted; }
    public void setConfigEntriesExtracted(int configEntriesExtracted) { this.configEntriesExtracted = configEntriesExtracted; }
    public int getCamelRoutesDiscovered() { return camelRoutesDiscovered; }
    public void setCamelRoutesDiscovered(int camelRoutesDiscovered) { this.camelRoutesDiscovered = camelRoutesDiscovered; }
    public String getMermaidClassDiagram() { return mermaidClassDiagram; }
    public void setMermaidClassDiagram(String mermaidClassDiagram) { this.mermaidClassDiagram = mermaidClassDiagram; }
    public String getPlantUmlClassDiagram() { return plantUmlClassDiagram; }
    public void setPlantUmlClassDiagram(String plantUmlClassDiagram) { this.plantUmlClassDiagram = plantUmlClassDiagram; }
    public String getMermaidDataFlowDiagram() { return mermaidDataFlowDiagram; }
    public void setMermaidDataFlowDiagram(String mermaidDataFlowDiagram) { this.mermaidDataFlowDiagram = mermaidDataFlowDiagram; }
    public String getPlantUmlDataFlowDiagram() { return plantUmlDataFlowDiagram; }
    public void setPlantUmlDataFlowDiagram(String plantUmlDataFlowDiagram) { this.plantUmlDataFlowDiagram = plantUmlDataFlowDiagram; }
    public Map<String, String> getArtifactUrls() { return artifactUrls; }
    public void setArtifactUrls(Map<String, String> artifactUrls) { this.artifactUrls = artifactUrls; }
    public List<ValidationIssue> getValidationIssues() { return validationIssues; }
    public void setValidationIssues(List<ValidationIssue> validationIssues) { this.validationIssues = validationIssues; }
    public List<CamelRouteInfo> getCamelRoutes() { return camelRoutes; }
    public void setCamelRoutes(List<CamelRouteInfo> camelRoutes) { this.camelRoutes = camelRoutes; }
    public List<String> getLogs() { return logs; }
    public void setLogs(List<String> logs) { this.logs = logs; }
}
