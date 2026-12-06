package com.autospec.model;

import java.util.ArrayList;
import java.util.List;

public class CamelRouteInfo {
    private String routeId;
    private String dslType; // XML or JAVA
    private String routeContextId;
    private String sourceFile;
    private String fromUri;
    private String resolvedFromUri;
    private List<String> toUris = new ArrayList<>();
    private List<String> resolvedToUris = new ArrayList<>();
    private List<String> processors = new ArrayList<>();
    private List<String> externalSystems = new ArrayList<>();
    private List<String> internalChains = new ArrayList<>();
    private List<String> resolvedChain = new ArrayList<>();
    private List<String> errorHandlers = new ArrayList<>();
    private List<String> propertyPlaceholders = new ArrayList<>();
    private List<String> referencedRouteContexts = new ArrayList<>();

    public String getRouteId() { return routeId; }
    public void setRouteId(String routeId) { this.routeId = routeId; }
    public String getDslType() { return dslType; }
    public void setDslType(String dslType) { this.dslType = dslType; }
    public String getRouteContextId() { return routeContextId; }
    public void setRouteContextId(String routeContextId) { this.routeContextId = routeContextId; }
    public String getSourceFile() { return sourceFile; }
    public void setSourceFile(String sourceFile) { this.sourceFile = sourceFile; }
    public String getFromUri() { return fromUri; }
    public void setFromUri(String fromUri) { this.fromUri = fromUri; }
    public String getResolvedFromUri() { return resolvedFromUri; }
    public void setResolvedFromUri(String resolvedFromUri) { this.resolvedFromUri = resolvedFromUri; }
    public List<String> getToUris() { return toUris; }
    public void setToUris(List<String> toUris) { this.toUris = toUris; }
    public List<String> getResolvedToUris() { return resolvedToUris; }
    public void setResolvedToUris(List<String> resolvedToUris) { this.resolvedToUris = resolvedToUris; }
    public List<String> getProcessors() { return processors; }
    public void setProcessors(List<String> processors) { this.processors = processors; }
    public List<String> getExternalSystems() { return externalSystems; }
    public void setExternalSystems(List<String> externalSystems) { this.externalSystems = externalSystems; }
    public List<String> getInternalChains() { return internalChains; }
    public void setInternalChains(List<String> internalChains) { this.internalChains = internalChains; }
    public List<String> getResolvedChain() { return resolvedChain; }
    public void setResolvedChain(List<String> resolvedChain) { this.resolvedChain = resolvedChain; }
    public List<String> getErrorHandlers() { return errorHandlers; }
    public void setErrorHandlers(List<String> errorHandlers) { this.errorHandlers = errorHandlers; }
    public List<String> getPropertyPlaceholders() { return propertyPlaceholders; }
    public void setPropertyPlaceholders(List<String> propertyPlaceholders) { this.propertyPlaceholders = propertyPlaceholders; }
    public List<String> getReferencedRouteContexts() { return referencedRouteContexts; }
    public void setReferencedRouteContexts(List<String> referencedRouteContexts) { this.referencedRouteContexts = referencedRouteContexts; }
}
