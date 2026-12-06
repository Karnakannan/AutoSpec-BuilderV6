package com.autospec.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "autospec")
public class AutoSpecProperties {

    private String workspaceDir = ".autospec";
    private String outputDir = "";
    private Antora antora = new Antora();
    private Cli cli = new Cli();
    private List<String> ignoredDirectories = new ArrayList<>(
            List.of(".git", "target", "build", "node_modules", ".idea", ".autospec", ".gradle")
    );

    public Path getWorkspacePath() {
        return Paths.get(workspaceDir).toAbsolutePath().normalize();
    }

    public Path getCachePath() {
        return getWorkspacePath().resolve("cache");
    }

    public Path getStagingPath() {
        return getWorkspacePath().resolve("staging");
    }

    public Path getOutputPath() {
        if (outputDir != null && !outputDir.isBlank()) {
            return Paths.get(outputDir.trim()).toAbsolutePath().normalize();
        }
        return getWorkspacePath().resolve("output");
    }

    public Path getAntoraRuntimePath() {
        return getWorkspacePath().resolve("antora-runtime");
    }

    public String getWorkspaceDir() { return workspaceDir; }
    public void setWorkspaceDir(String workspaceDir) { this.workspaceDir = workspaceDir; }
    public String getOutputDir() { return outputDir; }
    public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
    public Antora getAntora() { return antora; }
    public void setAntora(Antora antora) { this.antora = antora; }
    public Cli getCli() { return cli; }
    public void setCli(Cli cli) { this.cli = cli; }
    public List<String> getIgnoredDirectories() { return ignoredDirectories; }
    public void setIgnoredDirectories(List<String> ignoredDirectories) { this.ignoredDirectories = ignoredDirectories; }

    public static class Antora {
        private boolean bundledEnabled = true;
        private boolean autoDownload = true;
        private String customAntoraPath = "";
        private String customNodePath = "";
        private String uiBundleUrl = "https://gitlab.com/antora/antora-ui-default/-/jobs/artifacts/HEAD/raw/build/ui-bundle.zip?job=bundle-stable";
        private boolean uiBundleSnapshot = true;
        private String logLevel = "debug";
        private String logFormat = "pretty";
        private boolean stacktrace = true;
        private String cliPackage = "@antora/cli";
        private String siteGeneratorPackage = "@antora/site-generator";
        private String nodeCommand = "node";
        private String npmCommand = "npm";
        private String gitCommand = "git";
        private int installTimeoutSeconds = 300;
        private int buildTimeoutSeconds = 180;

        public boolean isBundledEnabled() { return bundledEnabled; }
        public void setBundledEnabled(boolean bundledEnabled) { this.bundledEnabled = bundledEnabled; }
        public boolean isAutoDownload() { return autoDownload; }
        public void setAutoDownload(boolean autoDownload) { this.autoDownload = autoDownload; }
        public String getCustomAntoraPath() { return customAntoraPath; }
        public void setCustomAntoraPath(String customAntoraPath) { this.customAntoraPath = customAntoraPath; }
        public String getCustomNodePath() { return customNodePath; }
        public void setCustomNodePath(String customNodePath) { this.customNodePath = customNodePath; }
        public String getUiBundleUrl() { return uiBundleUrl; }
        public void setUiBundleUrl(String uiBundleUrl) { this.uiBundleUrl = uiBundleUrl; }
        public boolean isUiBundleSnapshot() { return uiBundleSnapshot; }
        public void setUiBundleSnapshot(boolean uiBundleSnapshot) { this.uiBundleSnapshot = uiBundleSnapshot; }
        public String getLogLevel() { return logLevel; }
        public void setLogLevel(String logLevel) { this.logLevel = logLevel; }
        public String getLogFormat() { return logFormat; }
        public void setLogFormat(String logFormat) { this.logFormat = logFormat; }
        public boolean isStacktrace() { return stacktrace; }
        public void setStacktrace(boolean stacktrace) { this.stacktrace = stacktrace; }
        public String getCliPackage() { return cliPackage; }
        public void setCliPackage(String cliPackage) { this.cliPackage = cliPackage; }
        public String getSiteGeneratorPackage() { return siteGeneratorPackage; }
        public void setSiteGeneratorPackage(String siteGeneratorPackage) { this.siteGeneratorPackage = siteGeneratorPackage; }
        public String getNodeCommand() { return nodeCommand; }
        public void setNodeCommand(String nodeCommand) { this.nodeCommand = nodeCommand; }
        public String getNpmCommand() { return npmCommand; }
        public void setNpmCommand(String npmCommand) { this.npmCommand = npmCommand; }
        public String getGitCommand() { return gitCommand; }
        public void setGitCommand(String gitCommand) { this.gitCommand = gitCommand; }
        public int getInstallTimeoutSeconds() { return installTimeoutSeconds; }
        public void setInstallTimeoutSeconds(int installTimeoutSeconds) { this.installTimeoutSeconds = installTimeoutSeconds; }
        public int getBuildTimeoutSeconds() { return buildTimeoutSeconds; }
        public void setBuildTimeoutSeconds(int buildTimeoutSeconds) { this.buildTimeoutSeconds = buildTimeoutSeconds; }
    }

    public static class Cli {
        private boolean autoRun = false;
        private boolean exitAfterRun = true;
        private String projectName = "autospec-project";
        private String sourceFolders = "";
        private boolean decompileJars = true;
        private boolean runAntora = true;
        private boolean forceRebuild = false;

        public boolean isAutoRun() { return autoRun; }
        public void setAutoRun(boolean autoRun) { this.autoRun = autoRun; }
        public boolean isExitAfterRun() { return exitAfterRun; }
        public void setExitAfterRun(boolean exitAfterRun) { this.exitAfterRun = exitAfterRun; }
        public String getProjectName() { return projectName; }
        public void setProjectName(String projectName) { this.projectName = projectName; }
        public String getSourceFolders() { return sourceFolders; }
        public void setSourceFolders(String sourceFolders) { this.sourceFolders = sourceFolders; }
        public boolean isDecompileJars() { return decompileJars; }
        public void setDecompileJars(boolean decompileJars) { this.decompileJars = decompileJars; }
        public boolean isRunAntora() { return runAntora; }
        public void setRunAntora(boolean runAntora) { this.runAntora = runAntora; }
        public boolean isForceRebuild() { return forceRebuild; }
        public void setForceRebuild(boolean forceRebuild) { this.forceRebuild = forceRebuild; }
    }
}
