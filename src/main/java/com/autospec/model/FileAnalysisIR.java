package com.autospec.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-file Intermediate Representation cached on disk for incremental builds.
 */
public class FileAnalysisIR {
    private String filePath;
    private String sha256;
    private List<ClassNode> classes = new ArrayList<>();
    private List<EndpointInfo> endpoints = new ArrayList<>();
    private List<FlowEdge> flowEdges = new ArrayList<>();
    private List<ConfigEntry> configEntries = new ArrayList<>();
    private List<CamelRouteInfo> camelRoutes = new ArrayList<>();

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getSha256() { return sha256; }
    public void setSha256(String sha256) { this.sha256 = sha256; }
    public List<ClassNode> getClasses() { return classes; }
    public void setClasses(List<ClassNode> classes) { this.classes = classes; }
    public List<EndpointInfo> getEndpoints() { return endpoints; }
    public void setEndpoints(List<EndpointInfo> endpoints) { this.endpoints = endpoints; }
    public List<FlowEdge> getFlowEdges() { return flowEdges; }
    public void setFlowEdges(List<FlowEdge> flowEdges) { this.flowEdges = flowEdges; }
    public List<ConfigEntry> getConfigEntries() { return configEntries; }
    public void setConfigEntries(List<ConfigEntry> configEntries) { this.configEntries = configEntries; }
    public List<CamelRouteInfo> getCamelRoutes() { return camelRoutes; }
    public void setCamelRoutes(List<CamelRouteInfo> camelRoutes) { this.camelRoutes = camelRoutes; }
}
