package com.autospec.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AutoSpecProperties properties;

    public WebConfig(AutoSpecProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String outputUri = properties.getOutputPath().toUri().toString();
        if (!outputUri.endsWith("/")) {
            outputUri += "/";
        }
        registry.addResourceHandler("/output/**")
                .addResourceLocations(outputUri);
    }
}
