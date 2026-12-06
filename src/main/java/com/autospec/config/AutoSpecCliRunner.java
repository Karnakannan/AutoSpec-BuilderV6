package com.autospec.config;

import com.autospec.model.BuildRequest;
import com.autospec.model.BuildResult;
import com.autospec.service.BuildOrchestratorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Enables running AutoSpec Generator directly from a single fat JAR using VM arguments (-D...).
 */
@Component
public class AutoSpecCliRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AutoSpecCliRunner.class);

    private final AutoSpecProperties properties;
    private final BuildOrchestratorService orchestrator;
    private final ApplicationContext context;

    public AutoSpecCliRunner(
            AutoSpecProperties properties,
            BuildOrchestratorService orchestrator,
            ApplicationContext context) {
        this.properties = properties;
        this.orchestrator = orchestrator;
        this.context = context;
    }

    @Override
    public void run(String... args) {
        AutoSpecProperties.Cli cli = properties.getCli();
        if (!cli.isAutoRun() && (cli.getSourceFolders() == null || cli.getSourceFolders().isBlank())) {
            log.info("AutoSpec Generator running in Web Dashboard mode. Output directory: {}", properties.getOutputPath());
            return;
        }

        if (cli.getSourceFolders() == null || cli.getSourceFolders().isBlank()) {
            log.error("CLI auto-run enabled, but no source folders were provided. Pass -Dautospec.cli.source-folders=/path1,/path2");
            if (cli.isExitAfterRun()) {
                System.exit(SpringApplication.exit(context, () -> 1));
            }
            return;
        }

        log.info("Starting AutoSpec CLI build for project '{}'...", cli.getProjectName());
        BuildRequest request = new BuildRequest();
        request.setProjectName(cli.getProjectName());
        request.setSourceFolders(List.of(cli.getSourceFolders()));
        request.setDecompileJars(cli.isDecompileJars());
        request.setRunAntora(cli.isRunAntora());
        request.setForceRebuild(cli.isForceRebuild());

        BuildResult result = orchestrator.executeBuild(request);

        log.info("==================================================");
        log.info("AutoSpec CLI Build Complete");
        log.info("Build ID       : {}", result.getBuildId());
        log.info("Status         : {}", result.getStatus());
        log.info("Output Folder  : {}", properties.getOutputPath().resolve(result.getBuildId()));
        log.info("Classes / APIs : {} classes, {} endpoints", result.getClassesAnalyzed(), result.getEndpointsDiscovered());
        if (result.getCamelRoutesDiscovered() > 0) {
            log.info("Camel Routes   : {} route(s) -> camel-routes.json & camel-routes.html", result.getCamelRoutesDiscovered());
        }
        log.info("Cache Hits/Miss: {} / {}", result.getCacheHits(), result.getCacheMisses());
        log.info("==================================================");

        if (cli.isExitAfterRun()) {
            int exitCode = "FAILED".equals(result.getStatus()) ? 1 : 0;
            System.exit(SpringApplication.exit(context, () -> exitCode));
        }
    }
}
