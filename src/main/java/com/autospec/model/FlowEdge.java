package com.autospec.model;

import java.util.Objects;

public class FlowEdge {
    private String source;
    private String target;
    private String label;
    private String edgeType;

    public FlowEdge() {}

    public FlowEdge(String source, String target, String label, String edgeType) {
        this.source = source;
        this.target = target;
        this.label = label;
        this.edgeType = edgeType;
    }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getEdgeType() { return edgeType; }
    public void setEdgeType(String edgeType) { this.edgeType = edgeType; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FlowEdge that)) return false;
        return Objects.equals(source, that.source)
                && Objects.equals(target, that.target)
                && Objects.equals(label, that.label);
    }

    @Override
    public int hashCode() {
        return Objects.hash(source, target, label);
    }
}
