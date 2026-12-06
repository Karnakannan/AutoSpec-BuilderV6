package com.autospec.service;

import com.autospec.model.ConfigEntry;
import com.autospec.model.FileAnalysisIR;
import com.autospec.model.FlowEdge;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.yaml.snakeyaml.Yaml;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

@Service
public class ConfigAnalyzerService {

    private static final Logger log = LoggerFactory.getLogger(ConfigAnalyzerService.class);
    private final ObjectMapper objectMapper;
    private final CamelRouteAnalyzerService camelRouteAnalyzer;

    public ConfigAnalyzerService(ObjectMapper objectMapper, CamelRouteAnalyzerService camelRouteAnalyzer) {
        this.objectMapper = objectMapper;
        this.camelRouteAnalyzer = camelRouteAnalyzer;
    }

    public FileAnalysisIR analyzeConfig(IngestionService.ScannedFile file) {
        FileAnalysisIR ir = new FileAnalysisIR();
        ir.setFilePath(file.path().toString());
        ir.setSha256(file.sha256());

        try {
            switch (file.type()) {
                case YAML -> parseYaml(file.path(), ir);
                case PROPERTIES -> parseProperties(file.path(), ir);
                case XML -> parseXmlSecurely(file.path(), ir);
                case JSON -> parseJson(file.path(), ir);
                default -> {}
            }
        } catch (Exception e) {
            log.warn("Could not parse config file {}: {}", file.path(), e.getMessage());
        }

        for (ConfigEntry entry : ir.getConfigEntries()) {
            if ("DATABASE".equals(entry.getCategory())) {
                ir.getFlowEdges().add(new FlowEdge("Application", "Database[" + abbreviate(entry.getValue()) + "]", entry.getKey(), "DATA_ACCESS"));
            } else if ("MESSAGING".equals(entry.getCategory())) {
                ir.getFlowEdges().add(new FlowEdge("Application", "Broker[" + abbreviate(entry.getValue()) + "]", entry.getKey(), "EXTERNAL_IO"));
            } else if ("EXTERNAL_API".equals(entry.getCategory())) {
                ir.getFlowEdges().add(new FlowEdge("Application", "ExternalAPI[" + abbreviate(entry.getValue()) + "]", entry.getKey(), "EXTERNAL_IO"));
            }
        }

        return ir;
    }

    private void parseYaml(Path path, FileAnalysisIR ir) throws Exception {
        Yaml yaml = new Yaml();
        try (InputStream is = Files.newInputStream(path)) {
            for (Object doc : yaml.loadAll(is)) {
                if (doc instanceof Map<?, ?> map) {
                    flattenMap("", map, path.toString(), "YAML", ir);
                }
            }
        }
    }

    private void parseProperties(Path path, FileAnalysisIR ir) throws Exception {
        Properties props = new Properties();
        try (InputStream is = Files.newInputStream(path)) {
            props.load(is);
        }
        for (String key : props.stringPropertyNames()) {
            String value = maskSensitive(key, props.getProperty(key));
            ir.getConfigEntries().add(new ConfigEntry(path.toString(), "PROPERTIES", key, value, categorize(key, value)));
        }
    }

    private void parseJson(Path path, FileAnalysisIR ir) throws Exception {
        JsonNode root = objectMapper.readTree(path.toFile());
        flattenJson("", root, path.toString(), ir);
    }

    /**
     * Parses XML with strict XXE / DTD prevention.
     */
    private void parseXmlSecurely(Path path, FileAnalysisIR ir) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        dbf.setNamespaceAware(true);

        DocumentBuilder builder = dbf.newDocumentBuilder();
        Document doc = builder.parse(path.toFile());
        Element root = doc.getDocumentElement();
        if (root != null) {
            ir.getConfigEntries().add(new ConfigEntry(
                    path.toString(), "XML", "xml.rootElement", root.getTagName(), "GENERAL"
            ));
            extractXmlLeafNodes(root, root.getTagName(), path.toString(), ir, 0);
            camelRouteAnalyzer.analyzeXmlDocument(doc, path, ir);
        }
    }

    private void extractXmlLeafNodes(Node node, String prefix, String filePath, FileAnalysisIR ir, int depth) {
        if (depth > 5 || ir.getConfigEntries().size() > 200) return;
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                String key = prefix + "." + child.getNodeName();
                if (child.getChildNodes().getLength() == 1 && child.getFirstChild().getNodeType() == Node.TEXT_NODE) {
                    String val = child.getTextContent().trim();
                    if (!val.isBlank()) {
                        String safe = maskSensitive(key, val);
                        ir.getConfigEntries().add(new ConfigEntry(filePath, "XML", key, safe, categorize(key, safe)));
                    }
                } else {
                    extractXmlLeafNodes(child, key, filePath, ir, depth + 1);
                }
            }
        }
    }

    private void flattenMap(String prefix, Map<?, ?> map, String filePath, String format, FileAnalysisIR ir) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? String.valueOf(entry.getKey()) : prefix + "." + entry.getKey();
            Object val = entry.getValue();
            if (val instanceof Map<?, ?> nested) {
                flattenMap(key, nested, filePath, format, ir);
            } else if (val != null) {
                String safeVal = maskSensitive(key, String.valueOf(val));
                ir.getConfigEntries().add(new ConfigEntry(filePath, format, key, safeVal, categorize(key, safeVal)));
            }
        }
    }

    private void flattenJson(String prefix, JsonNode node, String filePath, FileAnalysisIR ir) {
        if (node == null || ir.getConfigEntries().size() > 200) return;
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
                flattenJson(key, entry.getValue(), filePath, ir);
            }
        } else if (node.isValueNode()) {
            String safeVal = maskSensitive(prefix, node.asText());
            ir.getConfigEntries().add(new ConfigEntry(filePath, "JSON", prefix, safeVal, categorize(prefix, safeVal)));
        }
    }

    private String categorize(String key, String value) {
        String k = key.toLowerCase(Locale.ROOT);
        String v = value.toLowerCase(Locale.ROOT);
        if (k.contains("datasource") || k.contains("jdbc") || v.startsWith("jdbc:")) return "DATABASE";
        if (k.contains("kafka") || k.contains("rabbit") || k.contains("jms") || k.contains("activemq") || k.contains("topic") || k.contains("queue")) return "MESSAGING";
        if (k.contains("url") || k.contains("endpoint") || k.contains("uri") || v.startsWith("http://") || v.startsWith("https://")) return "EXTERNAL_API";
        if (k.startsWith("server.") || k.contains("port")) return "SERVER";
        if (k.contains("security") || k.contains("oauth") || k.contains("jwt")) return "SECURITY";
        return "GENERAL";
    }

    private String maskSensitive(String key, String value) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.contains("password") || k.contains("secret") || k.contains("token") || k.contains("apikey")) {
            return "******";
        }
        return value;
    }

    private String abbreviate(String val) {
        if (val == null) return "";
        String cleaned = val.replace("\"", "").replace("[", "").replace("]", "");
        return cleaned.length() > 40 ? cleaned.substring(0, 37) + "..." : cleaned;
    }
}
