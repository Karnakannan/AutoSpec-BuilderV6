package com.autospec.model;

public class ConfigEntry {
    private String filePath;
    private String format;
    private String key;
    private String value;
    private String category;

    public ConfigEntry() {}

    public ConfigEntry(String filePath, String format, String key, String value, String category) {
        this.filePath = filePath;
        this.format = format;
        this.key = key;
        this.value = value;
        this.category = category;
    }

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
}
