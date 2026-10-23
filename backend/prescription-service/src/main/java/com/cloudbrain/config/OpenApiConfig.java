package com.cloudbrain.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cloudBrainOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI 智慧云脑诊疗平台接口文档")
                        .version("1.0.0")
                        .description("患者端、医生端、检查检验、药房、AI 与管理端后端接口"))
                .components(new Components().addSecuritySchemes(
                        "BearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                ))
                .addSecurityItem(new SecurityRequirement().addList("BearerAuth"));
    }

    @Bean
    public GroupedOpenApi authApi() {
        return GroupedOpenApi.builder()
                .group("认证接口")
                .pathsToMatch("/api/auth/**", "/api/patient/login", "/api/doctor/login")
                .build();
    }

    @Bean
    public GroupedOpenApi patientApi() {
        return GroupedOpenApi.builder()
                .group("患者端接口")
                .pathsToMatch("/api/patient/**", "/api/health-advice/**")
                .build();
    }

    @Bean
    public GroupedOpenApi doctorApi() {
        return GroupedOpenApi.builder()
                .group("医生端接口")
                .pathsToMatch("/api/doctor/**", "/api/consultation/**")
                .build();
    }

    @Bean
    public GroupedOpenApi registrationApi() {
        return GroupedOpenApi.builder()
                .group("挂号接口")
                .pathsToMatch("/api/department/**", "/api/registration/**")
                .build();
    }

    @Bean
    public GroupedOpenApi aiApi() {
        return GroupedOpenApi.builder()
                .group("AI 接口")
                .pathsToMatch("/api/ai/**", "/api/triage/**")
                .build();
    }

    @Bean
    public GroupedOpenApi recordApi() {
        return GroupedOpenApi.builder()
                .group("病历处方接口")
                .pathsToMatch("/api/medical-record/**", "/api/prescription/**")
                .build();
    }

    @Bean
    public GroupedOpenApi inspectionApi() {
        return GroupedOpenApi.builder()
                .group("检查检验接口")
                .pathsToMatch("/api/exam-*/**", "/api/lab-*/**")
                .build();
    }

    @Bean
    public GroupedOpenApi pharmacyApi() {
        return GroupedOpenApi.builder()
                .group("药房接口")
                .pathsToMatch("/api/pharmacy/**")
                .build();
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
                .group("管理端接口")
                .pathsToMatch("/api/admin/**")
                .build();
    }

    @Bean
    public GroupedOpenApi notificationApi() {
        return GroupedOpenApi.builder()
                .group("通知接口")
                .pathsToMatch("/api/notifications/**")
                .build();
    }
}
