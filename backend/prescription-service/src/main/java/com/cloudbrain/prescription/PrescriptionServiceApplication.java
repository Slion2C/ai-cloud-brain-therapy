package com.cloudbrain.prescription;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EnableDiscoveryClient
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.prescription",
        "com.cloudbrain.statistics",
        "com.cloudbrain.pharmacy",
        "com.cloudbrain.doctor.service",
        "com.cloudbrain.patient.service",
        "com.cloudbrain.auth.service",
        "com.cloudbrain.common",
        "com.cloudbrain.config"
})
@EntityScan(basePackages = {
        "com.cloudbrain.prescription.domain",
        "com.cloudbrain.pharmacy.domain",
        "com.cloudbrain.patient.domain",
        "com.cloudbrain.doctor.domain",
        "com.cloudbrain.department.domain",
        "com.cloudbrain.registration.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.prescription.repository",
        "com.cloudbrain.pharmacy.repository"
})
public class PrescriptionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PrescriptionServiceApplication.class, args);
    }
}

