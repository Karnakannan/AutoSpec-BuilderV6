package com.autospec.service;

import com.autospec.model.ClassNode;
import com.autospec.model.FlowEdge;
import com.autospec.model.ProjectModel;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

@Service
public class DiagramGeneratorService {

    public String generateMermaidClassDiagram(ProjectModel model) {
        StringBuilder sb = new StringBuilder("classDiagram\n");
        Set<String> knownClasses = new HashSet<>();
        model.getClasses().forEach(c -> knownClasses.add(c.getClassName()));

        for (ClassNode c : model.getClasses()) {
            String safeName = sanitizeId(c.getClassName());
            sb.append("    class ").append(safeName).append(" {\n");
            if (c.getStereotype() != null) {
                sb.append("        <<").append(c.getStereotype()).append(">>\n");
            }
            c.getFields().stream().limit(8).forEach(f ->
                    sb.append("        +").append(f.replace("<", "~").replace(">", "~")).append("\n"));
            c.getMethods().stream().limit(8).forEach(m ->
                    sb.append("        +").append(m.replace("<", "~").replace(">", "~")).append("\n"));
            sb.append("    }\n");

            if (c.getSuperClass() != null && knownClasses.contains(c.getSuperClass())) {
                sb.append("    ").append(sanitizeId(c.getSuperClass())).append(" <|-- ").append(safeName).append("\n");
            }
            for (String iface : c.getInterfaces()) {
                if (knownClasses.contains(iface)) {
                    sb.append("    ").append(sanitizeId(iface)).append(" <|.. ").append(safeName).append("\n");
                }
            }
            for (String assoc : c.getAssociations()) {
                if (knownClasses.contains(assoc) && !assoc.equals(c.getClassName())) {
                    sb.append("    ").append(safeName).append(" --> ").append(sanitizeId(assoc)).append("\n");
                }
            }
        }
        return sb.toString();
    }

    public String generatePlantUmlClassDiagram(ProjectModel model) {
        StringBuilder sb = new StringBuilder("@startuml\n");
        sb.append("skinparam classAttributeIconSize 0\n");
        Set<String> knownClasses = new HashSet<>();
        model.getClasses().forEach(c -> knownClasses.add(c.getClassName()));

        for (ClassNode c : model.getClasses()) {
            String keyword = "INTERFACE".equals(c.getKind()) ? "interface" : "class";
            sb.append(keyword).append(" ").append(c.getClassName())
              .append(" <<").append(c.getStereotype()).append(">> {\n");
            c.getFields().stream().limit(10).forEach(f -> sb.append("  + ").append(f).append("\n"));
            c.getMethods().stream().limit(10).forEach(m -> sb.append("  + ").append(m).append("\n"));
            sb.append("}\n");

            if (c.getSuperClass() != null && knownClasses.contains(c.getSuperClass())) {
                sb.append(c.getSuperClass()).append(" <|-- ").append(c.getClassName()).append("\n");
            }
            for (String iface : c.getInterfaces()) {
                if (knownClasses.contains(iface)) {
                    sb.append(iface).append(" <|.. ").append(c.getClassName()).append("\n");
                }
            }
            for (String assoc : c.getAssociations()) {
                if (knownClasses.contains(assoc) && !assoc.equals(c.getClassName())) {
                    sb.append(c.getClassName()).append(" --> ").append(assoc).append("\n");
                }
            }
        }
        sb.append("@enduml\n");
        return sb.toString();
    }

    public String generateMermaidDataFlowDiagram(ProjectModel model) {
        StringBuilder sb = new StringBuilder("flowchart LR\n");
        if (model.getFlowEdges().isEmpty()) {
            sb.append("    Client([External Client]) --> App[").append(sanitizeLabel(model.getProjectName())).append("]\n");
            return sb.toString();
        }
        int count = 0;
        for (FlowEdge edge : model.getFlowEdges()) {
            if (count++ > 150) break;
            String srcId = sanitizeId(edge.getSource());
            String tgtId = sanitizeId(edge.getTarget());
            String label = sanitizeLabel(edge.getLabel());
            sb.append("    ").append(srcId).append("[\"").append(sanitizeLabel(edge.getSource())).append("\"]")
              .append(" -->|").append(label).append("| ")
              .append(tgtId).append("[\"").append(sanitizeLabel(edge.getTarget())).append("\"]\n");
        }
        return sb.toString();
    }

    public String generatePlantUmlDataFlowDiagram(ProjectModel model) {
        StringBuilder sb = new StringBuilder("@startuml\n");
        sb.append("left to right direction\n");
        for (FlowEdge edge : model.getFlowEdges()) {
            sb.append("\"").append(sanitizeLabel(edge.getSource())).append("\" --> \"")
              .append(sanitizeLabel(edge.getTarget())).append("\" : ")
              .append(sanitizeLabel(edge.getLabel())).append("\n");
        }
        sb.append("@enduml\n");
        return sb.toString();
    }

    private String sanitizeId(String raw) {
        if (raw == null || raw.isBlank()) return "Node";
        return raw.replaceAll("[^a-zA-Z0-9_]", "_");
    }

    private String sanitizeLabel(String raw) {
        if (raw == null) return "";
        return raw.replace("\"", "'").replace("|", "/").replace("\n", " ").trim();
    }
}
