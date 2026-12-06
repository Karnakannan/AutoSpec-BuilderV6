package com.autospec;

import com.autospec.config.AutoSpecProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AutoSpecProperties.class)
public class AutoSpecApplication {

    public static void main(String[] args) {
        SpringApplication.run(AutoSpecApplication.class, args);
    }
}
