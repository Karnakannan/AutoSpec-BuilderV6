package com.autospec.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.ArrayList;
import java.util.List;

public class BuildRequest {

    @NotBlank(message = "projectName is required")
    private String projectName = "sample-service";

    @NotEmpty(message = "At least one source folder path is required")
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    private List<String> sourceFolders = new ArrayList<>();

    private boolean forceRebuild = false;
    private boolean runAntora = true;
    private boolean decompileJars = true;

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public List<String> getSourceFolders() { return sourceFolders; }
    public void setSourceFolders(List<String> sourceFolders) { this.sourceFolders = sourceFolders; }
    public boolean isForceRebuild() { return forceRebuild; }
    public void setForceRebuild(boolean forceRebuild) { this.forceRebuild = forceRebuild; }
    public boolean isRunAntora() { return runAntora; }
    public void setRunAntora(boolean runAntora) { this.runAntora = runAntora; }
    public boolean isDecompileJars() { return decompileJars; }
    public void setDecompileJars(boolean decompileJars) { this.decompileJars = decompileJars; }
}
