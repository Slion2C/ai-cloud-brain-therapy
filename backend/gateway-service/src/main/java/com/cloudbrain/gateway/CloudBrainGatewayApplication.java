package com.cloudbrain.gateway;

import com.cloudbrain.gateway.config.GatewayAuthProperties;
import com.cloudbrain.gateway.config.GatewayMtlsProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({GatewayAuthProperties.class, GatewayMtlsProperties.class})
public class CloudBrainGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(CloudBrainGatewayApplication.class, args);
    }
}
