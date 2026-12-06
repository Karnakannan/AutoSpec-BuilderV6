package com.autospec.service;

import com.autospec.model.ClassNode;
import com.autospec.model.EndpointInfo;
import com.autospec.model.FileAnalysisIR;
import com.autospec.model.FlowEdge;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class CodeAnalyzerService {

    private static final Logger log = LoggerFactory.getLogger(CodeAnalyzerService.class);
    private final CamelRouteAnalyzerService camelRouteAnalyzer;

    public CodeAnalyzerService(CamelRouteAnalyzerService camelRouteAnalyzer) {
        this.camelRouteAnalyzer = camelRouteAnalyzer;
    }

    static {
        StaticJavaParser.getParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21);
    }

    private static final Set<String> PRIMITIVE_OR_JDK_TYPES = Set.of(
            "String", "Integer", "Long", "Double", "Float", "Boolean", "BigDecimal",
            "LocalDate", "LocalDateTime", "Instant", "UUID", "Object", "Logger",
            "List", "Set", "Map", "Optional", "int", "long", "boolean", "double", "float", "void"
    );

    public FileAnalysisIR analyzeJavaFile(Path filePath, String sha256, boolean fromDecompiledJar) {
        FileAnalysisIR ir = new FileAnalysisIR();
        ir.setFilePath(filePath.toString());
        ir.setSha256(sha256);

        try {
            CompilationUnit cu = StaticJavaParser.parse(filePath);
            String packageName = cu.getPackageDeclaration()
                    .map(p -> p.getNameAsString())
                    .orElse("");

            for (ClassOrInterfaceDeclaration decl : cu.findAll(ClassOrInterfaceDeclaration.class)) {
                ClassNode node = new ClassNode();
                node.setPackageName(packageName);
                node.setClassName(decl.getNameAsString());
                node.setKind(decl.isInterface() ? "INTERFACE" : "CLASS");
                node.setSourceFile(filePath.toString());
                node.setFromDecompiledJar(fromDecompiledJar);

                decl.getExtendedTypes().stream().findFirst()
                        .ifPresent(t -> node.setSuperClass(t.getNameAsString()));
                decl.getImplementedTypes().forEach(t -> node.getInterfaces().add(t.getNameAsString()));
                decl.getAnnotations().forEach(a -> node.getAnnotations().add(a.getNameAsString()));
                node.setStereotype(determineStereotype(node.getAnnotations(), decl.getNameAsString()));

                for (FieldDeclaration field : decl.getFields()) {
                    String typeName = stripGenerics(field.getElementType().asString());
                    field.getVariables().forEach(v -> {
                        node.getFields().add(v.getNameAsString() + ": " + field.getElementType().asString());
                        if (!PRIMITIVE_OR_JDK_TYPES.contains(typeName) && !node.getAssociations().contains(typeName)) {
                            node.getAssociations().add(typeName);
                            ir.getFlowEdges().add(new FlowEdge(node.getClassName(), typeName, "uses", "CALL"));
                        }
                    });
                }

                String basePath = extractRequestMappingPath(decl.getAnnotations());
                boolean isController = "CONTROLLER".equals(node.getStereotype());

                for (MethodDeclaration method : decl.getMethods()) {
                    node.getMethods().add(method.getNameAsString() + "(): " + method.getType().asString());
                    if (isController) {
                        extractEndpoint(decl.getNameAsString(), basePath, method).ifPresent(ep -> {
                            ir.getEndpoints().add(ep);
                            ir.getFlowEdges().add(new FlowEdge(
                                    "Client",
                                    decl.getNameAsString(),
                                    ep.getHttpMethod() + " " + ep.getPath(),
                                    "HTTP_IN"
                            ));
                        });
                    }
                }

                ir.getClasses().add(node);
            }

            for (RecordDeclaration rec : cu.findAll(RecordDeclaration.class)) {
                ClassNode node = new ClassNode();
                node.setPackageName(packageName);
                node.setClassName(rec.getNameAsString());
                node.setKind("RECORD");
                node.setStereotype("DTO");
                node.setSourceFile(filePath.toString());
                node.setFromDecompiledJar(fromDecompiledJar);
                rec.getParameters().forEach(p -> node.getFields().add(p.getNameAsString() + ": " + p.getTypeAsString()));
                ir.getClasses().add(node);
            }

            camelRouteAnalyzer.analyzeJavaCompilationUnit(cu, filePath, ir);

            for (EnumDeclaration en : cu.findAll(EnumDeclaration.class)) {
                ClassNode node = new ClassNode();
                node.setPackageName(packageName);
                node.setClassName(en.getNameAsString());
                node.setKind("ENUM");
                node.setStereotype("ENUM");
                node.setSourceFile(filePath.toString());
                node.setFromDecompiledJar(fromDecompiledJar);
                en.getEntries().forEach(e -> node.getFields().add(e.getNameAsString()));
                ir.getClasses().add(node);
            }

        } catch (Exception e) {
            log.debug("Skipping unparseable Java file {}: {}", filePath.getFileName(), e.getMessage());
        }

        return ir;
    }

    private Optional<EndpointInfo> extractEndpoint(String controllerName, String basePath, MethodDeclaration method) {
        for (AnnotationExpr ann : method.getAnnotations()) {
            String name = ann.getNameAsString();
            String httpMethod = switch (name) {
                case "GetMapping" -> "GET";
                case "PostMapping" -> "POST";
                case "PutMapping" -> "PUT";
                case "DeleteMapping" -> "DELETE";
                case "PatchMapping" -> "PATCH";
                case "RequestMapping" -> extractHttpMethodFromRequestMapping(ann);
                default -> null;
            };
            if (httpMethod != null) {
                EndpointInfo ep = new EndpointInfo();
                ep.setHttpMethod(httpMethod);
                ep.setPath(normalizePath(basePath, extractAnnotationPath(ann)));
                ep.setControllerClass(controllerName);
                ep.setMethodName(method.getNameAsString());
                ep.setSummary(controllerName + "." + method.getNameAsString());
                ep.setResponseType(method.getType().asString());

                for (Parameter param : method.getParameters()) {
                    if (param.isAnnotationPresent("RequestBody")) {
                        ep.setRequestBodyType(param.getTypeAsString());
                    } else if (param.isAnnotationPresent("PathVariable")) {
                        ep.getParameters().add(new EndpointInfo.ParamInfo(
                                param.getNameAsString(), "path", param.getTypeAsString(), true
                        ));
                    } else if (param.isAnnotationPresent("RequestParam")) {
                        ep.getParameters().add(new EndpointInfo.ParamInfo(
                                param.getNameAsString(), "query", param.getTypeAsString(), false
                        ));
                    } else if (param.isAnnotationPresent("RequestHeader")) {
                        ep.getParameters().add(new EndpointInfo.ParamInfo(
                                param.getNameAsString(), "header", param.getTypeAsString(), false
                        ));
                    }
                }
                return Optional.of(ep);
            }
        }
        return Optional.empty();
    }

    private String determineStereotype(List<String> annotations, String className) {
        if (annotations.contains("RestController") || annotations.contains("Controller")) return "CONTROLLER";
        if (annotations.contains("Service")) return "SERVICE";
        if (annotations.contains("Repository")) return "REPOSITORY";
        if (annotations.contains("Configuration")) return "CONFIG";
        if (annotations.contains("Entity") || annotations.contains("Document")) return "ENTITY";
        if (annotations.contains("Component")) return "COMPONENT";
        if (className.endsWith("DTO") || className.endsWith("Request") || className.endsWith("Response")) return "DTO";
        return "CLASS";
    }

    private String extractRequestMappingPath(List<AnnotationExpr> annotations) {
        for (AnnotationExpr ann : annotations) {
            if ("RequestMapping".equals(ann.getNameAsString())) {
                return extractAnnotationPath(ann);
            }
        }
        return "";
    }

    private String extractAnnotationPath(AnnotationExpr ann) {
        if (ann instanceof SingleMemberAnnotationExpr single) {
            return cleanQuotes(single.getMemberValue().toString());
        } else if (ann instanceof NormalAnnotationExpr normal) {
            for (MemberValuePair pair : normal.getPairs()) {
                if ("value".equals(pair.getNameAsString()) || "path".equals(pair.getNameAsString())) {
                    return cleanQuotes(pair.getValue().toString());
                }
            }
        }
        return "";
    }

    private String extractHttpMethodFromRequestMapping(AnnotationExpr ann) {
        if (ann instanceof NormalAnnotationExpr normal) {
            for (MemberValuePair pair : normal.getPairs()) {
                if ("method".equals(pair.getNameAsString())) {
                    Expression val = pair.getValue();
                    String text = val.toString().toUpperCase();
                    if (text.contains("POST")) return "POST";
                    if (text.contains("PUT")) return "PUT";
                    if (text.contains("DELETE")) return "DELETE";
                    if (text.contains("PATCH")) return "PATCH";
                }
            }
        }
        return "GET";
    }

    private String normalizePath(String base, String sub) {
        String combined = (base + "/" + sub).replaceAll("/+", "/");
        if (!combined.startsWith("/")) combined = "/" + combined;
        if (combined.length() > 1 && combined.endsWith("/")) {
            combined = combined.substring(0, combined.length() - 1);
        }
        return combined;
    }

    private String cleanQuotes(String s) {
        return s.replace("\"", "").replace("{", "").replace("}", "").trim();
    }

    private String stripGenerics(String type) {
        int idx = type.indexOf('<');
        String base = idx > 0 ? type.substring(0, idx) : type;
        return base.replace("[]", "").trim();
    }
}
