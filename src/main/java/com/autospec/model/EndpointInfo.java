package com.autospec.model;

import java.util.ArrayList;
import java.util.List;

public class EndpointInfo {
    private String httpMethod;
    private String path;
    private String controllerClass;
    private String methodName;
    private String summary;
    private String requestBodyType;
    private String responseType;
    private String camelTargetUri;
    private List<ParamInfo> parameters = new ArrayList<>();

    public static class ParamInfo {
        private String name;
        private String in;
        private String type;
        private boolean required;

        public ParamInfo() {}

        public ParamInfo(String name, String in, String type, boolean required) {
            this.name = name;
            this.in = in;
            this.type = type;
            this.required = required;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getIn() { return in; }
        public void setIn(String in) { this.in = in; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public boolean isRequired() { return required; }
        public void setRequired(boolean required) { this.required = required; }
    }

    public String getHttpMethod() { return httpMethod; }
    public void setHttpMethod(String httpMethod) { this.httpMethod = httpMethod; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getControllerClass() { return controllerClass; }
    public void setControllerClass(String controllerClass) { this.controllerClass = controllerClass; }
    public String getMethodName() { return methodName; }
    public void setMethodName(String methodName) { this.methodName = methodName; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getRequestBodyType() { return requestBodyType; }
    public void setRequestBodyType(String requestBodyType) { this.requestBodyType = requestBodyType; }
    public String getResponseType() { return responseType; }
    public void setResponseType(String responseType) { this.responseType = responseType; }
    public String getCamelTargetUri() { return camelTargetUri; }
    public void setCamelTargetUri(String camelTargetUri) { this.camelTargetUri = camelTargetUri; }
    public List<ParamInfo> getParameters() { return parameters; }
    public void setParameters(List<ParamInfo> parameters) { this.parameters = parameters; }
}
