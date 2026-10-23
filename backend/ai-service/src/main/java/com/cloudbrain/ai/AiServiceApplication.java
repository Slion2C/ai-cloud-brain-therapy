package com.cloudbrain.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EnableDiscoveryClient
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.ai",
        "com.cloudbrain.examai",
        "com.cloudbrain.clinicalai",
        "com.cloudbrain.healthadvice",
        "com.cloudbrain.triage",
        "com.cloudbrain.rule",
        "com.cloudbrain.auth.service",
        "com.cloudbrain.patient.service",
        "com.cloudbrain.doctor.service",
        "com.cloudbrain.admin.service",
        "com.cloudbrain.common",
        "com.cloudbrain.config"
})
@EntityScan(basePackages = {
        "com.cloudbrain.ai.config.domain",
        "com.cloudbrain.ai.log.domain",
        "com.cloudbrain.ai.prompt.domain",
        "com.cloudbrain.ai.rag.domain",
        "com.cloudbrain.triage.domain",
        "com.cloudbrain.rule.domain",
        "com.cloudbrain.patient.domain",
        "com.cloudbrain.department.domain",
        "com.cloudbrain.doctor.domain",
        "com.cloudbrain.admin.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.ai.config.repository",
        "com.cloudbrain.ai.log.repository",
        "com.cloudbrain.ai.prompt.repository",
        "com.cloudbrain.ai.rag.repository",
        "com.cloudbrain.triage.repository",
        "com.cloudbrain.rule.repository"
})
public class AiServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiServiceApplication.class, args);
    }
}
