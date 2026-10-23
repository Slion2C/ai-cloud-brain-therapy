package com.cloudbrain.inspection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableDiscoveryClient
@EnableScheduling
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.examlesion",
        "com.cloudbrain.labworkflow",
        "com.cloudbrain.examarchive",
        "com.cloudbrain.inspection",
        "com.cloudbrain.examai",
        "com.cloudbrain.training",
        "com.cloudbrain.statistics",
        "com.cloudbrain.device",
        "com.cloudbrain.examorder",
        "com.cloudbrain.laborder",
        "com.cloudbrain.examresult",
        "com.cloudbrain.labresult",
        "com.cloudbrain.attachment",
        "com.cloudbrain.doctor.service",
        "com.cloudbrain.patient.service",
        "com.cloudbrain.auth.service",
        "com.cloudbrain.common",
        "com.cloudbrain.config"
})
@EntityScan(basePackages = {
        "com.cloudbrain.examlesion",
        "com.cloudbrain.labworkflow",
        "com.cloudbrain.examarchive",
        "com.cloudbrain.examai",
        "com.cloudbrain.training",
        "com.cloudbrain.examorder.domain",
        "com.cloudbrain.device.domain",
        "com.cloudbrain.laborder.domain",
        "com.cloudbrain.examresult.domain",
        "com.cloudbrain.labresult.domain",
        "com.cloudbrain.attachment.domain",
        "com.cloudbrain.patient.domain",
        "com.cloudbrain.doctor.domain",
        "com.cloudbrain.department.domain",
        "com.cloudbrain.registration.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.examlesion",
        "com.cloudbrain.labworkflow",
        "com.cloudbrain.examarchive",
        "com.cloudbrain.examai",
        "com.cloudbrain.training",
        "com.cloudbrain.examorder.repository",
        "com.cloudbrain.device.repository",
        "com.cloudbrain.laborder.repository",
        "com.cloudbrain.examresult.repository",
        "com.cloudbrain.labresult.repository",
        "com.cloudbrain.attachment.repository"
})
public class InspectionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InspectionServiceApplication.class, args);
    }
}

