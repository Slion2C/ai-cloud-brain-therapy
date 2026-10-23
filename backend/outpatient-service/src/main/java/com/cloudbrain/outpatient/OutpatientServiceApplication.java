package com.cloudbrain.outpatient;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EnableDiscoveryClient
@ConfigurationPropertiesScan(basePackages = "com.cloudbrain.config")
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.outpatient",
       "com.cloudbrain.copilot",
       "com.cloudbrain.bodymarker",
       "com.cloudbrain.consultation",
       "com.cloudbrain.medicalrecord",
       "com.cloudbrain.registration",
       "com.cloudbrain.auth",
       "com.cloudbrain.common",
       "com.cloudbrain.config"
})
@EntityScan(basePackages = {
        "com.cloudbrain.copilot.domain",
        "com.cloudbrain.consultation.domain",
        "com.cloudbrain.medicalrecord.domain",
        "com.cloudbrain.patient.domain",
        "com.cloudbrain.doctor.domain",
        "com.cloudbrain.department.domain",
       "com.cloudbrain.registration.domain"
        ,"com.cloudbrain.bodymarker.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.copilot.repository",
        "com.cloudbrain.consultation.repository",
        "com.cloudbrain.medicalrecord.repository",
       "com.cloudbrain.registration.repository"
        ,"com.cloudbrain.bodymarker.repository"
})
public class OutpatientServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OutpatientServiceApplication.class, args);
    }
}

