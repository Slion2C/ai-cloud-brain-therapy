package com.cloudbrain.adminservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

@EnableDiscoveryClient
@SpringBootApplication
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@ComponentScan(basePackages = {
        "com.cloudbrain.admin",
        "com.cloudbrain.adminservice",
        "com.cloudbrain.auth.service",
        "com.cloudbrain.common",
        "com.cloudbrain.config"
}, excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "com\\.cloudbrain\\.config\\.DataInitializer"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "com\\.cloudbrain\\.config\\.Notification.*")
})
public class AdminServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminServiceApplication.class, args);
    }
}

