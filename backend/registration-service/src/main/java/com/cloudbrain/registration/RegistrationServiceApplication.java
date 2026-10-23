package com.cloudbrain.registration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EnableDiscoveryClient
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.registration",
        "com.cloudbrain.statistics",
        "com.cloudbrain.department",
        "com.cloudbrain.doctor",
        "com.cloudbrain.patient",
        "com.cloudbrain.auth.service",
        "com.cloudbrain.common",
        "com.cloudbrain.config"
})
@EntityScan(basePackages = {
        "com.cloudbrain.registration.domain",
        "com.cloudbrain.department.domain",
        "com.cloudbrain.doctor.domain",
        "com.cloudbrain.patient.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.registration.repository",
        "com.cloudbrain.department.repository",
        "com.cloudbrain.doctor.repository",
        "com.cloudbrain.patient.repository"
})
public class RegistrationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RegistrationServiceApplication.class, args);
    }
}

