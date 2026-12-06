package com.autospec.service;

import com.autospec.model.CamelRouteInfo;
import com.autospec.model.ProjectModel;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CamelRouteReportService {

    public record RouteReportOutputs(Path jsonPath, Path htmlPath) {}

    private final ObjectMapper objectMapper;

    public CamelRouteReportService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public RouteReportOutputs generateAndWrite(ProjectModel model, Path outputDir) throws IOException {
        Files.createDirectories(outputDir);

        List<CamelRouteInfo> routes = model.getCamelRoutes();
        Set<String> allExternalSystems = new LinkedHashSet<>();
        long xmlCount = routes.stream().filter(r -> "XML".equals(r.getDslType())).count();
        long javaCount = routes.stream().filter(r -> "JAVA".equals(r.getDslType())).count();
        long chainedCount = routes.stream().filter(r -> r.getResolvedChain() != null && r.getResolvedChain().size() > 1).count();
        for (CamelRouteInfo r : routes) {
            if (r.getExternalSystems() != null) {
                allExternalSystems.addAll(r.getExternalSystems());
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectName", model.getProjectName());
        payload.put("totalRoutes", routes.size());
        payload.put("xmlDslRoutes", xmlCount);
        payload.put("javaDslRoutes", javaCount);
        payload.put("chainedRoutes", chainedCount);
        payload.put("externalSystems", allExternalSystems);
        payload.put("routes", routes);

        Path jsonPath = outputDir.resolve("camel-routes.json");
        Files.writeString(jsonPath, objectMapper.writeValueAsString(payload));

        Path htmlPath = outputDir.resolve("camel-routes.html");
        Files.writeString(htmlPath, buildHtmlReport(model.getProjectName(), routes, xmlCount, javaCount, chainedCount, allExternalSystems));

        return new RouteReportOutputs(jsonPath, htmlPath);
    }

    private String buildHtmlReport(String projectName, List<CamelRouteInfo> routes, long xmlCount, long javaCount, long chainedCount, Set<String> externalSystems) {
        StringBuilder rows = new StringBuilder();
        for (CamelRouteInfo r : routes) {
            String fromDisplay = (r.getResolvedFromUri() != null && !r.getResolvedFromUri().equals(r.getFromUri()))
                    ? r.getFromUri() + " => " + r.getResolvedFromUri()
                    : r.getFromUri();
            List<String> toDisplay = (r.getResolvedToUris() != null && !r.getResolvedToUris().isEmpty())
                    ? r.getResolvedToUris()
                    : r.getToUris();
            String ctxBadge = (r.getRouteContextId() != null && !r.getRouteContextId().isBlank())
                    ? "<br><span class='muted'>ctx: " + esc(r.getRouteContextId()) + "</span>"
                    : "";

            rows.append("<tr>")
                .append("<td><strong>").append(esc(r.getRouteId())).append("</strong>").append(ctxBadge).append("</td>")
                .append("<td><span class='badge'>").append(esc(r.getDslType())).append("</span></td>")
                .append("<td><code>").append(esc(fromDisplay)).append("</code></td>")
                .append("<td>").append(formatList(toDisplay)).append("</td>")
                .append("<td>").append(formatList(r.getResolvedChain())).append("</td>")
                .append("<td>").append(formatList(r.getProcessors())).append("</td>")
                .append("<td>").append(formatList(r.getErrorHandlers())).append("</td>")
                .append("<td>").append(formatBadges(r.getExternalSystems())).append("</td>")
                .append("<td class='muted'>").append(esc(r.getSourceFile())).append("</td>")
                .append("</tr>\n");
        }

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <title>%s — Apache Camel Routes Report</title>
                  <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #0f172a; color: #f8fafc; margin: 0; padding: 24px; }
                    h1 { color: #38bdf8; margin-top: 0; }
                    .stats { display: flex; gap: 16px; flex-wrap: wrap; margin-bottom: 20px; }
                    .card { background: #1e293b; border: 1px solid #334155; border-radius: 8px; padding: 14px 20px; min-width: 150px; }
                    .card .num { font-size: 24px; font-weight: 700; color: #38bdf8; }
                    .card .lbl { font-size: 12px; color: #94a3b8; }
                    table { width: 100%%; border-collapse: collapse; background: #1e293b; border: 1px solid #334155; }
                    th, td { text-align: left; padding: 10px 12px; border-bottom: 1px solid #334155; vertical-align: top; font-size: 12px; }
                    th { background: #0f172a; color: #38bdf8; }
                    code { background: #0f172a; padding: 2px 6px; border-radius: 4px; font-size: 11px; color: #e2e8f0; display: inline-block; margin: 2px 0; }
                    .badge { background: rgba(56,189,248,0.18); color: #38bdf8; padding: 2px 8px; border-radius: 999px; font-size: 11px; font-weight: 600; display: inline-block; margin: 2px; }
                    .muted { color: #94a3b8; font-size: 11px; word-break: break-all; }
                  </style>
                </head>
                <body>
                  <h1>%s — Apache Camel Routes Information</h1>
                  <div class="stats">
                    <div class="card"><div class="num">%d</div><div class="lbl">Total Routes</div></div>
                    <div class="card"><div class="num">%d</div><div class="lbl">XML DSL Routes</div></div>
                    <div class="card"><div class="num">%d</div><div class="lbl">Java DSL Routes</div></div>
                    <div class="card"><div class="num">%d</div><div class="lbl">Chained Routes</div></div>
                    <div class="card"><div class="num">%d</div><div class="lbl">External Systems</div></div>
                  </div>
                  <table>
                    <thead>
                      <tr>
                        <th>Route ID / Context</th>
                        <th>DSL</th>
                        <th>From URI</th>
                        <th>To / Destinations</th>
                        <th>Resolved Chain</th>
                        <th>Processors / EIPs</th>
                        <th>Error Handling</th>
                        <th>External Systems</th>
                        <th>Source File</th>
                      </tr>
                    </thead>
                    <tbody>
                      %s
                    </tbody>
                  </table>
                </body>
                </html>
                """.formatted(
                esc(projectName), esc(projectName),
                routes.size(), xmlCount, javaCount, chainedCount, externalSystems.size(),
                rows.toString()
        );
    }

    private String formatList(List<String> items) {
        if (items == null || items.isEmpty()) return "<span class='muted'>—</span>";
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            sb.append("<code>").append(esc(item)).append("</code><br>");
        }
        return sb.toString();
    }

    private String formatBadges(List<String> items) {
        if (items == null || items.isEmpty()) return "<span class='muted'>Internal</span>";
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            sb.append("<span class='badge'>").append(esc(item)).append("</span> ");
        }
        return sb.toString();
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
