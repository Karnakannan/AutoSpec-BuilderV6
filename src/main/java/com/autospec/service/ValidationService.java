package com.autospec.service;

import com.autospec.model.ValidationIssue;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ValidationService {

    public List<ValidationIssue> validateAll(
            String openApiYaml,
            String openApiJson,
            String mermaidClass,
            String mermaidFlow,
            String plantUmlClass,
            String plantUmlFlow) {

        List<ValidationIssue> issues = new ArrayList<>();

        validateOpenApi(openApiYaml, "openapi.yaml", issues);
        validateOpenApi(openApiJson, "openapi.json", issues);
        validateMermaid(mermaidClass, "classDiagram", "class-diagram.mmd", issues);
        validateMermaid(mermaidFlow, "flowchart", "data-flow.mmd", issues);
        validatePlantUml(plantUmlClass, "class-diagram.puml", issues);
        validatePlantUml(plantUmlFlow, "data-flow.puml", issues);

        return issues;
    }

    private void validateOpenApi(String specContent, String location, List<ValidationIssue> issues) {
        if (specContent == null || specContent.isBlank()) {
            issues.add(new ValidationIssue("ERROR", "OPENAPI", "Generated OpenAPI content is empty", location));
            return;
        }
        SwaggerParseResult result = new OpenAPIV3Parser().readContents(specContent, null, null);
        if (result.getOpenAPI() == null) {
            issues.add(new ValidationIssue("ERROR", "OPENAPI", "Failed to parse OpenAPI specification", location));
        }
        if (result.getMessages() != null) {
            for (String msg : result.getMessages()) {
                issues.add(new ValidationIssue("WARNING", "OPENAPI", msg, location));
            }
        }
    }

    private void validateMermaid(String diagram, String expectedHeader, String location, List<ValidationIssue> issues) {
        if (diagram == null || !diagram.trim().startsWith(expectedHeader)) {
            issues.add(new ValidationIssue("ERROR", "DIAGRAM", "Missing expected Mermaid header: " + expectedHeader, location));
            return;
        }
        long openBraces = diagram.chars().filter(c -> c == '{').count();
        long closeBraces = diagram.chars().filter(c -> c == '}').count();
        if (openBraces != closeBraces) {
            issues.add(new ValidationIssue("ERROR", "DIAGRAM", "Unbalanced braces in Mermaid diagram", location));
        }
    }

    private void validatePlantUml(String diagram, String location, List<ValidationIssue> issues) {
        if (diagram == null || !diagram.contains("@startuml") || !diagram.contains("@enduml")) {
            issues.add(new ValidationIssue("ERROR", "DIAGRAM", "PlantUML diagram missing @startuml/@enduml tags", location));
        }
    }
}
