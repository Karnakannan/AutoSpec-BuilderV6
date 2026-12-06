package com.autospec.service;

import com.autospec.model.CamelRouteInfo;
import com.autospec.model.ConfigEntry;
import com.autospec.model.EndpointInfo;
import com.autospec.model.FileAnalysisIR;
import com.autospec.model.FlowEdge;
import com.autospec.model.ProjectModel;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CamelRouteAnalyzerService {

    private static final Pattern CAMEL_PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([^}:]+)(?::([^}]*))?\\}\\}");
    private static final List<String> REST_VERBS = List.of("get", "post", "put", "delete", "patch", "head");

    /**
     * Extracts Apache Camel XML DSL routes, routeContexts, REST DSL endpoints,
     * error handlers, onException blocks, and propertyPlaceholders from an XXE-safely parsed DOM.
     */
    public void analyzeXmlDocument(Document doc, Path filePath, FileAnalysisIR ir) {
        if (doc == null || doc.getDocumentElement() == null) return;
        Element root = doc.getDocumentElement();
        if (!isCamelXml(root)) return;

        // 1. Collect context-level <routeContextRef>, <propertyPlaceholder>, <errorHandler>, <onException>
        List<String> routeContextRefs = new ArrayList<>();
        for (Element refEl : findElementsByLocalName(root, "routeContextRef")) {
            String ref = getAttr(refEl, "ref");
            if (!ref.isBlank()) routeContextRefs.add(ref);
        }

        List<String> docPlaceholders = new ArrayList<>();
        for (Element phEl : findElementsByLocalName(root, "propertyPlaceholder")) {
            String loc = getAttr(phEl, "location");
            String id = getAttr(phEl, "id");
            if (!loc.isBlank()) {
                docPlaceholders.add((id.isBlank() ? "" : id + "=") + loc);
            }
        }

        List<String> contextErrorHandlers = extractErrorHandlers(root, false);

        // 2. Parse Camel XML REST DSL (<restConfiguration> & <rest>) -> OpenAPI EndpointInfo
        extractRestDslEndpoints(root, filePath, ir);

        // 3. Parse <route> elements (including those inside <routeContext id="...">)
        List<Element> routeElements = findElementsByLocalName(root, "route");
        int autoIndex = 1;
        for (Element routeEl : routeElements) {
            // Skip inline <route> already embedded inside a <rest> verb if it has no <from>
            boolean insideRest = isDescendantOf(routeEl, "rest");

            CamelRouteInfo info = new CamelRouteInfo();
            info.setDslType("XML");
            info.setSourceFile(filePath.toString());

            String routeContextId = findEnclosingRouteContextId(routeEl);
            if (!routeContextId.isBlank()) {
                info.setRouteContextId(routeContextId);
            }
            if (!routeContextRefs.isEmpty()) {
                info.setReferencedRouteContexts(new ArrayList<>(routeContextRefs));
            }

            String id = getAttr(routeEl, "id");
            if (id.isBlank()) id = getAttr(routeEl, "routeId");
            if (id.isBlank()) {
                String prefix = !routeContextId.isBlank() ? routeContextId : filePath.getFileName().toString();
                id = prefix + "#route-" + autoIndex++;
            }
            info.setRouteId(id);

            Set<String> externalSystems = new LinkedHashSet<>();
            Set<String> internalChains = new LinkedHashSet<>();
            Set<String> toUris = new LinkedHashSet<>();
            Set<String> processors = new LinkedHashSet<>();
            Set<String> placeholders = new LinkedHashSet<>(docPlaceholders);

            for (Element fromEl : findElementsByLocalName(routeEl, "from")) {
                String uri = getAttr(fromEl, "uri");
                if (!uri.isBlank() && info.getFromUri() == null) {
                    info.setFromUri(uri);
                    classifyUri(uri, externalSystems, internalChains);
                    collectUriPlaceholders(uri, placeholders);
                }
            }

            if (insideRest && info.getFromUri() == null) {
                info.setFromUri("rest:" + findParentRestPath(routeEl));
                externalSystems.add("REST/HTTP");
            }

            for (String targetTag : List.of("to", "toD", "wireTap", "enrich", "pollEnrich")) {
                for (Element el : findElementsByLocalName(routeEl, targetTag)) {
                    String uri = getAttr(el, "uri");
                    if (!uri.isBlank()) {
                        toUris.add(uri);
                        classifyUri(uri, externalSystems, internalChains);
                        collectUriPlaceholders(uri, placeholders);
                    }
                }
            }

            for (Element beanEl : findElementsByLocalName(routeEl, "bean")) {
                String ref = getAttr(beanEl, "ref");
                String beanType = getAttr(beanEl, "beanType");
                String method = getAttr(beanEl, "method");
                String label = !ref.isBlank() ? ref : beanType;
                if (!label.isBlank()) {
                    processors.add("bean:" + label + (method.isBlank() ? "" : "." + method + "()"));
                }
            }

            for (Element procEl : findElementsByLocalName(routeEl, "process")) {
                String ref = getAttr(procEl, "ref");
                if (!ref.isBlank()) processors.add("process:" + ref);
            }

            for (String eipTag : List.of("choice", "split", "aggregate", "multicast", "recipientList", "marshal", "unmarshal", "transform", "doTry")) {
                if (!findElementsByLocalName(routeEl, eipTag).isEmpty()) {
                    processors.add("eip:" + eipTag);
                }
            }

            // Route-level + context-level error handlers and onException
            Set<String> handlers = new LinkedHashSet<>(contextErrorHandlers);
            String errorHandlerRef = getAttr(routeEl, "errorHandlerRef");
            if (!errorHandlerRef.isBlank()) {
                handlers.add("errorHandlerRef:" + errorHandlerRef);
            }
            handlers.addAll(extractErrorHandlers(routeEl, true));

            // Classify any dead-letter URIs from error handlers
            for (Element ehEl : findElementsByLocalName(root, "errorHandler")) {
                String dlq = getAttr(ehEl, "deadLetterUri");
                if (!dlq.isBlank()) {
                    classifyUri(dlq, externalSystems, internalChains);
                    collectUriPlaceholders(dlq, placeholders);
                }
            }

            info.setToUris(new ArrayList<>(toUris));
            info.setProcessors(new ArrayList<>(processors));
            info.setExternalSystems(new ArrayList<>(externalSystems));
            info.setInternalChains(new ArrayList<>(internalChains));
            info.setErrorHandlers(new ArrayList<>(handlers));
            info.setPropertyPlaceholders(new ArrayList<>(placeholders));

            if (info.getFromUri() != null || !info.getToUris().isEmpty()) {
                ir.getCamelRoutes().add(info);
                addFlowEdges(info, ir);
            }
        }
    }

    /**
     * Extracts Apache Camel Java DSL routes from classes extending RouteBuilder / EndpointRouteBuilder.
     */
    public void analyzeJavaCompilationUnit(CompilationUnit cu, Path filePath, FileAnalysisIR ir) {
        if (cu == null) return;
        for (ClassOrInterfaceDeclaration decl : cu.findAll(ClassOrInterfaceDeclaration.class)) {
            boolean isRouteBuilder = decl.getExtendedTypes().stream()
                    .anyMatch(t -> t.getNameAsString().contains("RouteBuilder"));
            if (!isRouteBuilder) continue;

            int routeCounter = 1;
            List<MethodCallExpr> fromCalls = decl.findAll(MethodCallExpr.class).stream()
                    .filter(mc -> "from".equals(mc.getNameAsString()) && !mc.getArguments().isEmpty())
                    .toList();

            for (MethodCallExpr fromCall : fromCalls) {
                CamelRouteInfo info = new CamelRouteInfo();
                info.setDslType("JAVA");
                info.setSourceFile(filePath.toString());

                String fromUri = extractExprText(fromCall.getArgument(0));
                info.setFromUri(fromUri);

                Set<String> externalSystems = new LinkedHashSet<>();
                Set<String> internalChains = new LinkedHashSet<>();
                Set<String> toUris = new LinkedHashSet<>();
                Set<String> processors = new LinkedHashSet<>();
                Set<String> placeholders = new LinkedHashSet<>();
                classifyUri(fromUri, externalSystems, internalChains);
                collectUriPlaceholders(fromUri, placeholders);

                MethodCallExpr topChain = fromCall;
                while (topChain.getParentNode().isPresent() && topChain.getParentNode().get() instanceof MethodCallExpr parentMc) {
                    topChain = parentMc;
                }

                String routeId = null;
                for (MethodCallExpr call : topChain.findAll(MethodCallExpr.class)) {
                    String name = call.getNameAsString();
                    if ("routeId".equals(name) && !call.getArguments().isEmpty()) {
                        routeId = extractExprText(call.getArgument(0));
                    } else if (("to".equals(name) || "toD".equals(name) || "wireTap".equals(name)) && !call.getArguments().isEmpty()) {
                        String uri = extractExprText(call.getArgument(0));
                        if (!uri.isBlank()) {
                            toUris.add(uri);
                            classifyUri(uri, externalSystems, internalChains);
                            collectUriPlaceholders(uri, placeholders);
                        }
                    } else if ("bean".equals(name) && !call.getArguments().isEmpty()) {
                        processors.add("bean:" + extractExprText(call.getArgument(0)));
                    } else if ("process".equals(name) && !call.getArguments().isEmpty()) {
                        processors.add("process:" + extractExprText(call.getArgument(0)));
                    } else if (List.of("choice", "split", "aggregate", "multicast", "marshal", "unmarshal").contains(name)) {
                        processors.add("eip:" + name);
                    }
                }

                info.setRouteId(routeId != null && !routeId.isBlank()
                        ? routeId
                        : decl.getNameAsString() + "#route-" + routeCounter++);
                info.setToUris(new ArrayList<>(toUris));
                info.setProcessors(new ArrayList<>(processors));
                info.setExternalSystems(new ArrayList<>(externalSystems));
                info.setInternalChains(new ArrayList<>(internalChains));
                info.setPropertyPlaceholders(new ArrayList<>(placeholders));

                ir.getCamelRoutes().add(info);
                addFlowEdges(info, ir);
            }
        }
    }

    /**
     * Post-merge enrichment:
     * 1) Resolves {{property.key}} placeholders using extracted project configs (YAML/properties).
     * 2) Resolves cross-route chains (direct:, direct-vm:, seda:, vm:) end-to-end across XML/Java files
     *    and adds inter-route FlowEdges for the Data Flow Diagram.
     */
    public void enrichAndResolveRoutes(ProjectModel model) {
        if (model.getCamelRoutes().isEmpty()) return;

        // Build config lookup map for {{...}} placeholder resolution
        Map<String, String> configMap = new HashMap<>();
        for (ConfigEntry entry : model.getConfigs()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                configMap.putIfAbsent(entry.getKey().trim(), entry.getValue().trim());
            }
        }

        // 1. Resolve {{key}} placeholders in fromUri and toUris
        for (CamelRouteInfo route : model.getCamelRoutes()) {
            if (route.getFromUri() != null) {
                route.setResolvedFromUri(resolvePlaceholders(route.getFromUri(), configMap));
            }
            List<String> resolvedTos = new ArrayList<>();
            for (String to : route.getToUris()) {
                resolvedTos.add(resolvePlaceholders(to, configMap));
            }
            route.setResolvedToUris(resolvedTos);
        }

        // 2. Index routes by their normalized internal consumer endpoint (direct:, direct-vm:, seda:, vm:)
        Map<String, CamelRouteInfo> internalConsumerMap = new LinkedHashMap<>();
        for (CamelRouteInfo route : model.getCamelRoutes()) {
            String key = normalizeInternalEndpoint(route.getResolvedFromUri() != null ? route.getResolvedFromUri() : route.getFromUri());
            if (key != null) {
                internalConsumerMap.putIfAbsent(key, route);
            }
        }

        // 3. Traverse downstream hops for each route with cycle protection
        for (CamelRouteInfo route : model.getCamelRoutes()) {
            List<String> chain = new ArrayList<>();
            Set<String> visited = new LinkedHashSet<>();
            chain.add(route.getRouteId());
            visited.add(route.getRouteId());

            resolveDownstreamChain(route, internalConsumerMap, chain, visited, model);
            if (chain.size() > 1) {
                route.setResolvedChain(chain);
            }
        }
    }

    private void resolveDownstreamChain(
            CamelRouteInfo current,
            Map<String, CamelRouteInfo> consumerMap,
            List<String> chain,
            Set<String> visited,
            ProjectModel model) {
        List<String> targets = !current.getResolvedToUris().isEmpty() ? current.getResolvedToUris() : current.getToUris();
        for (String targetUri : targets) {
            String key = normalizeInternalEndpoint(targetUri);
            if (key != null && consumerMap.containsKey(key)) {
                CamelRouteInfo next = consumerMap.get(key);
                model.getFlowEdges().add(new FlowEdge(
                        "CamelRoute[" + current.getRouteId() + "]",
                        "CamelRoute[" + next.getRouteId() + "]",
                        key,
                        "CALL"
                ));
                if (!visited.contains(next.getRouteId())) {
                    visited.add(next.getRouteId());
                    chain.add(key + " -> " + next.getRouteId());
                    resolveDownstreamChain(next, consumerMap, chain, visited, model);
                }
            }
        }
    }

    private void extractRestDslEndpoints(Element root, Path filePath, FileAnalysisIR ir) {
        String contextPath = "";
        List<Element> restConfigs = findElementsByLocalName(root, "restConfiguration");
        if (!restConfigs.isEmpty()) {
            contextPath = getAttr(restConfigs.get(0), "contextPath");
        }

        for (Element restEl : findElementsByLocalName(root, "rest")) {
            String basePath = getAttr(restEl, "path");
            String tag = !basePath.isBlank() ? "CamelRest[" + basePath + "]" : "CamelRest[" + filePath.getFileName() + "]";

            NodeList children = restEl.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node child = children.item(i);
                if (!(child instanceof Element verbEl)) continue;
                String verb = localName(verbEl).toLowerCase(Locale.ROOT);
                if (!REST_VERBS.contains(verb)) continue;

                String subUri = getAttr(verbEl, "uri");
                if (subUri.isBlank()) subUri = getAttr(verbEl, "path");
                String fullPath = normalizeHttpPath(contextPath, basePath, subUri);

                EndpointInfo ep = new EndpointInfo();
                ep.setHttpMethod(verb.toUpperCase(Locale.ROOT));
                ep.setPath(fullPath);
                ep.setControllerClass(tag);
                String opId = getAttr(verbEl, "id");
                ep.setMethodName(!opId.isBlank() ? opId : verb + "_" + fullPath.replaceAll("[^a-zA-Z0-9]", "_"));

                String desc = findFirstChildText(verbEl, "description");
                ep.setSummary(!desc.isBlank() ? desc : tag + " " + ep.getHttpMethod() + " " + fullPath);

                String reqType = getAttr(verbEl, "type");
                if (!reqType.isBlank()) ep.setRequestBodyType(reqType);
                String respType = getAttr(verbEl, "outType");
                ep.setResponseType(!respType.isBlank() ? respType : "Object");

                for (Element paramEl : findElementsByLocalName(verbEl, "param")) {
                    String pName = getAttr(paramEl, "name");
                    if (pName.isBlank()) continue;
                    String pIn = getAttr(paramEl, "type");
                    if (pIn.isBlank() || "body".equalsIgnoreCase(pIn)) continue;
                    String dataType = getAttr(paramEl, "dataType");
                    boolean required = !"false".equalsIgnoreCase(getAttr(paramEl, "required"));
                    ep.getParameters().add(new EndpointInfo.ParamInfo(
                            pName,
                            pIn.toLowerCase(Locale.ROOT),
                            dataType.isBlank() ? "String" : dataType,
                            required
                    ));
                }

                // Target route URI (<to uri="direct:..."/> or inline <route><to uri="..."/></route>)
                List<Element> tos = findElementsByLocalName(verbEl, "to");
                if (!tos.isEmpty()) {
                    String targetUri = getAttr(tos.get(0), "uri");
                    if (!targetUri.isBlank()) {
                        ep.setCamelTargetUri(targetUri);
                        ir.getFlowEdges().add(new FlowEdge(tag, abbreviate(targetUri), "camel-to", "CALL"));
                    }
                }

                ir.getEndpoints().add(ep);
                ir.getFlowEdges().add(new FlowEdge("Client", tag, ep.getHttpMethod() + " " + fullPath, "HTTP_IN"));
            }
        }
    }

    private List<String> extractErrorHandlers(Element scope, boolean routeLevelOnly) {
        List<String> handlers = new ArrayList<>();
        if (!routeLevelOnly) {
            for (Element eh : findElementsByLocalName(scope, "errorHandler")) {
                String id = getAttr(eh, "id");
                String type = getAttr(eh, "type");
                String dlq = getAttr(eh, "deadLetterUri");
                StringBuilder sb = new StringBuilder("errorHandler");
                if (!id.isBlank()) sb.append(":").append(id);
                if (!type.isBlank()) sb.append("(").append(type).append(")");
                if (!dlq.isBlank()) sb.append("->").append(dlq);
                handlers.add(sb.toString());
            }
        }

        for (Element onEx : findElementsByLocalName(scope, "onException")) {
            if (!routeLevelOnly && isDescendantOf(onEx, "route")) continue;
            List<String> exceptions = new ArrayList<>();
            for (Element exEl : findElementsByLocalName(onEx, "exception")) {
                String txt = exEl.getTextContent().trim();
                if (!txt.isBlank()) {
                    int dot = txt.lastIndexOf('.');
                    exceptions.add(dot >= 0 ? txt.substring(dot + 1) : txt);
                }
            }
            String handled = findFirstChildText(onEx, "handled");
            List<Element> tos = findElementsByLocalName(onEx, "to");
            String target = tos.isEmpty() ? "" : getAttr(tos.get(0), "uri");

            StringBuilder sb = new StringBuilder("onException(");
            sb.append(exceptions.isEmpty() ? "*" : String.join(",", exceptions)).append(")");
            if (!handled.isBlank()) sb.append("[handled=").append(handled.trim()).append("]");
            if (!target.isBlank()) sb.append("->").append(target);
            handlers.add(sb.toString());
        }
        return handlers;
    }

    private String resolvePlaceholders(String uri, Map<String, String> configMap) {
        if (uri == null || !uri.contains("{{")) return uri;
        Matcher m = CAMEL_PLACEHOLDER_PATTERN.matcher(uri);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1).trim();
            String defaultVal = m.group(2);
            String resolved = configMap.getOrDefault(key, defaultVal != null ? defaultVal : m.group(0));
            m.appendReplacement(sb, Matcher.quoteReplacement(resolved));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private void collectUriPlaceholders(String uri, Set<String> collector) {
        if (uri == null || !uri.contains("{{")) return;
        Matcher m = CAMEL_PLACEHOLDER_PATTERN.matcher(uri);
        while (m.find()) {
            collector.add("{{" + m.group(1).trim() + "}}");
        }
    }

    private String normalizeInternalEndpoint(String uri) {
        if (uri == null || uri.isBlank()) return null;
        String trimmed = uri.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("direct:") || lower.startsWith("direct-vm:") || lower.startsWith("seda:") || lower.startsWith("vm:")) {
            int qIdx = trimmed.indexOf('?');
            return qIdx > 0 ? trimmed.substring(0, qIdx) : trimmed;
        }
        return null;
    }

    private String findEnclosingRouteContextId(Element el) {
        Node parent = el.getParentNode();
        while (parent instanceof Element pEl) {
            if ("routeContext".equals(localName(pEl))) {
                return getAttr(pEl, "id");
            }
            parent = pEl.getParentNode();
        }
        return "";
    }

    private String findParentRestPath(Element el) {
        Node parent = el.getParentNode();
        while (parent instanceof Element pEl) {
            if ("rest".equals(localName(pEl))) {
                return getAttr(pEl, "path");
            }
            parent = pEl.getParentNode();
        }
        return "";
    }

    private boolean isDescendantOf(Element el, String ancestorLocalName) {
        Node parent = el.getParentNode();
        while (parent instanceof Element pEl) {
            if (ancestorLocalName.equals(localName(pEl))) return true;
            parent = pEl.getParentNode();
        }
        return false;
    }

    private String findFirstChildText(Element parent, String targetLocalName) {
        List<Element> found = findElementsByLocalName(parent, targetLocalName);
        if (found.isEmpty()) return "";
        return found.get(0).getTextContent().trim().replaceAll("\\s+", " ");
    }

    private String normalizeHttpPath(String contextPath, String basePath, String subPath) {
        String combined = (contextPath + "/" + basePath + "/" + subPath).replaceAll("/+", "/");
        if (!combined.startsWith("/")) combined = "/" + combined;
        if (combined.length() > 1 && combined.endsWith("/")) {
            combined = combined.substring(0, combined.length() - 1);
        }
        return combined;
    }

    private void addFlowEdges(CamelRouteInfo route, FileAnalysisIR ir) {
        String routeNode = "CamelRoute[" + route.getRouteId() + "]";
        if (route.getFromUri() != null && !route.getFromUri().isBlank()) {
            ir.getFlowEdges().add(new FlowEdge(abbreviate(route.getFromUri()), routeNode, "from", "EXTERNAL_IO"));
        }
        for (String to : route.getToUris()) {
            ir.getFlowEdges().add(new FlowEdge(routeNode, abbreviate(to), "to", "EXTERNAL_IO"));
        }
    }

    private boolean isCamelXml(Element root) {
        String local = localName(root);
        if ("camelContext".equals(local) || "routeContext".equals(local) || "routes".equals(local) || "route".equals(local) || "rests".equals(local)) {
            return true;
        }
        String ns = root.getNamespaceURI();
        if (ns != null && ns.toLowerCase(Locale.ROOT).contains("camel.apache.org")) {
            return true;
        }
        return !findElementsByLocalName(root, "camelContext").isEmpty()
                || !findElementsByLocalName(root, "routeContext").isEmpty()
                || !findElementsByLocalName(root, "routes").isEmpty()
                || !findElementsByLocalName(root, "rests").isEmpty();
    }

    private List<Element> findElementsByLocalName(Element parent, String targetLocalName) {
        List<Element> results = new ArrayList<>();
        NodeList nodes = parent.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node n = nodes.item(i);
            if (n instanceof Element el && targetLocalName.equals(localName(el))) {
                results.add(el);
            }
        }
        if (targetLocalName.equals(localName(parent))) {
            results.add(0, parent);
        }
        return results;
    }

    private String localName(Element el) {
        String name = el.getLocalName();
        if (name != null) return name;
        String tag = el.getTagName();
        int idx = tag.indexOf(':');
        return idx >= 0 ? tag.substring(idx + 1) : tag;
    }

    private String getAttr(Element el, String attr) {
        String val = el.getAttribute(attr);
        return val == null ? "" : val.trim();
    }

    private String extractExprText(Expression expr) {
        String raw = expr.toString().trim();
        if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() >= 2) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }

    private void classifyUri(String uri, Set<String> externalSystems, Set<String> internalChains) {
        if (uri == null || uri.isBlank()) return;
        String lower = uri.toLowerCase(Locale.ROOT);
        if (lower.startsWith("direct:") || lower.startsWith("direct-vm:") || lower.startsWith("seda:") || lower.startsWith("vm:")) {
            internalChains.add(uri);
        } else if (lower.startsWith("kafka:")) {
            externalSystems.add("Kafka");
        } else if (lower.startsWith("jms:")) {
            externalSystems.add("JMS");
        } else if (lower.startsWith("activemq:")) {
            externalSystems.add("ActiveMQ");
        } else if (lower.startsWith("rabbitmq:") || lower.startsWith("spring-rabbitmq:")) {
            externalSystems.add("RabbitMQ");
        } else if (lower.startsWith("sftp:") || lower.startsWith("ftp:") || lower.startsWith("ftps:")) {
            externalSystems.add("FTP/SFTP");
        } else if (lower.startsWith("file:")) {
            externalSystems.add("File System");
        } else if (lower.startsWith("http:") || lower.startsWith("https:") || lower.startsWith("rest:") || lower.startsWith("jetty:") || lower.startsWith("netty-http:") || lower.startsWith("cxf:")) {
            externalSystems.add("REST/HTTP");
        } else if (lower.startsWith("jdbc:") || lower.startsWith("sql:") || lower.startsWith("jpa:") || lower.startsWith("mybatis:")) {
            externalSystems.add("Database");
        } else if (lower.startsWith("timer:") || lower.startsWith("quartz:") || lower.startsWith("scheduler:")) {
            externalSystems.add("Scheduler/Timer");
        }
    }

    private String abbreviate(String val) {
        if (val == null) return "";
        String cleaned = val.replace("\"", "").replace("[", "").replace("]", "");
        return cleaned.length() > 45 ? cleaned.substring(0, 42) + "..." : cleaned;
    }
}
