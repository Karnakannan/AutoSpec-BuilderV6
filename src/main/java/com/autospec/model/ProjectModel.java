package com.autospec.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ProjectModel {
    private String projectName;
    private List<ClassNode> classes = new ArrayList<>();
    private List<EndpointInfo> endpoints = new ArrayList<>();
    private Set<FlowEdge> flowEdges = new LinkedHashSet<>();
    private List<ConfigEntry> configs = new ArrayList<>();
    private List<String> decompiledJars = new ArrayList<>();
    private List<CamelRouteInfo> camelRoutes = new ArrayList<>();

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public List<ClassNode> getClasses() { return classes; }
    public void setClasses(List<ClassNode> classes) { this.classes = classes; }
    public List<EndpointInfo> getEndpoints() { return endpoints; }
    public void setEndpoints(List<EndpointInfo> endpoints) { this.endpoints = endpoints; }
    public Set<FlowEdge> getFlowEdges() { return flowEdges; }
    public void setFlowEdges(Set<FlowEdge> flowEdges) { this.flowEdges = flowEdges; }
    public List<ConfigEntry> getConfigs() { return configs; }
    public void setConfigs(List<ConfigEntry> configs) { this.configs = configs; }
    public List<String> getDecompiledJars() { return decompiledJars; }
    public void setDecompiledJars(List<String> decompiledJars) { this.decompiledJars = decompiledJars; }
    public List<CamelRouteInfo> getCamelRoutes() { return camelRoutes; }
    public void setCamelRoutes(List<CamelRouteInfo> camelRoutes) { this.camelRoutes = camelRoutes; }
}
