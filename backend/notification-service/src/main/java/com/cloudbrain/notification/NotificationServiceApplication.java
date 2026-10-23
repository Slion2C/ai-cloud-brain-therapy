package com.cloudbrain.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableDiscoveryClient
@EnableScheduling
@ConfigurationPropertiesScan(basePackages = {
        "com.cloudbrain.config",
        "com.cloudbrain.notification.config"
})
@SpringBootApplication(scanBasePackages = {
        "com.cloudbrain.notification",
        "com.cloudbrain.config",
        "com.cloudbrain.auth",
        "com.cloudbrain.common"
})
@EntityScan(basePackages = {
        "com.cloudbrain.notification.domain",
        "com.cloudbrain.notification.template.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.cloudbrain.notification.repository",
        "com.cloudbrain.notification.template.repository"
})
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}

