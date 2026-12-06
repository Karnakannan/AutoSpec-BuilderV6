package com.autospec.model;

import java.util.ArrayList;
import java.util.List;

public class ClassNode {
    private String packageName;
    private String className;
    private String kind;
    private String stereotype;
    private String superClass;
    private List<String> interfaces = new ArrayList<>();
    private List<String> annotations = new ArrayList<>();
    private List<String> fields = new ArrayList<>();
    private List<String> methods = new ArrayList<>();
    private List<String> associations = new ArrayList<>();
    private String sourceFile;
    private boolean fromDecompiledJar;

    public String getFullName() {
        return (packageName == null || packageName.isBlank()) ? className : packageName + "." + className;
    }

    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public String getStereotype() { return stereotype; }
    public void setStereotype(String stereotype) { this.stereotype = stereotype; }
    public String getSuperClass() { return superClass; }
    public void setSuperClass(String superClass) { this.superClass = superClass; }
    public List<String> getInterfaces() { return interfaces; }
    public void setInterfaces(List<String> interfaces) { this.interfaces = interfaces; }
    public List<String> getAnnotations() { return annotations; }
    public void setAnnotations(List<String> annotations) { this.annotations = annotations; }
    public List<String> getFields() { return fields; }
    public void setFields(List<String> fields) { this.fields = fields; }
    public List<String> getMethods() { return methods; }
    public void setMethods(List<String> methods) { this.methods = methods; }
    public List<String> getAssociations() { return associations; }
    public void setAssociations(List<String> associations) { this.associations = associations; }
    public String getSourceFile() { return sourceFile; }
    public void setSourceFile(String sourceFile) { this.sourceFile = sourceFile; }
    public boolean isFromDecompiledJar() { return fromDecompiledJar; }
    public void setFromDecompiledJar(boolean fromDecompiledJar) { this.fromDecompiledJar = fromDecompiledJar; }
}
