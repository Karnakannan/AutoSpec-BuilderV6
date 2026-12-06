package com.autospec.model;

public class ValidationIssue {
    private String severity; // ERROR, WARNING, INFO
    private String category; // OPENAPI, DIAGRAM, ANTORA, INGESTION
    private String message;
    private String location;

    public ValidationIssue() {}

    public ValidationIssue(String severity, String category, String message, String location) {
        this.severity = severity;
        this.category = category;
        this.message = message;
        this.location = location;
    }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
}
