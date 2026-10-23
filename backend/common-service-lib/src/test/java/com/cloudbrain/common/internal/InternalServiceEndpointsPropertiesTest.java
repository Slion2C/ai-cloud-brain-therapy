package com.cloudbrain.common.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("InternalServiceEndpointsProperties unit tests")
class InternalServiceEndpointsPropertiesTest {

    private InternalServiceEndpointsProperties properties;

    @BeforeEach
    void setUp() {
        properties = new InternalServiceEndpointsProperties();
    }

    @Test
    @DisplayName("default constructor populates all expected service endpoints")
    void defaultEndpoints_populated() {
        var endpoints = properties.getEndpoints();
        assertThat(endpoints)
                .containsKey("auth-service")
                .containsKey("ai-service")
                .containsKey("notification-service")
                .containsKey("registration-service")
                .containsKey("outpatient-service")
                .containsKey("prescription-service")
                .containsKey("inspection-service")
                .containsKey("admin-service");
    }

    @Test
    @DisplayName("baseUrl returns correct localhost URL for known service")
    void baseUrl_knownService() {
        assertThat(properties.baseUrl("auth-service")).isEqualTo("http://localhost:8082");
    }

    @Test
    @DisplayName("baseUrl returns correct URL for ai-service")
    void baseUrl_aiService() {
        assertThat(properties.baseUrl("ai-service")).isEqualTo("http://localhost:8083");
    }

    @Test
    @DisplayName("baseUrl returns correct URL for notification-service")
    void baseUrl_notificationService() {
        assertThat(properties.baseUrl("notification-service")).isEqualTo("http://localhost:8084");
    }

    @Test
    @DisplayName("baseUrl returns correct URL for admin-service")
    void baseUrl_adminService() {
        assertThat(properties.baseUrl("admin-service")).isEqualTo("http://localhost:8089");
    }

    @Test
    @DisplayName("baseUrl throws InternalServiceException for unknown service")
    void baseUrl_unknownService() {
        assertThatThrownBy(() -> properties.baseUrl("unknown-service"))
                .isInstanceOf(InternalServiceException.class)
                .hasMessageContaining("Missing internal endpoint config for unknown-service");
    }

    @Test
    @DisplayName("baseUrl throws InternalServiceException for null service name")
    void baseUrl_nullService() {
        assertThatThrownBy(() -> properties.baseUrl(null))
                .isInstanceOf(InternalServiceException.class);
    }

    @Test
    @DisplayName("Endpoint class getter and setter work correctly")
    void endpoint_getterAndSetter() {
        InternalServiceEndpointsProperties.Endpoint endpoint =
                new InternalServiceEndpointsProperties.Endpoint();
        endpoint.setBaseUrl("http://custom:9999");
        assertThat(endpoint.getBaseUrl()).isEqualTo("http://custom:9999");
    }

    @Test
    @DisplayName("Endpoint constructor sets baseUrl")
    void endpoint_constructor() {
        InternalServiceEndpointsProperties.Endpoint endpoint =
                new InternalServiceEndpointsProperties.Endpoint("http://test:1234");
        assertThat(endpoint.getBaseUrl()).isEqualTo("http://test:1234");
    }

    @Test
    @DisplayName("getEndpoints returns mutable map")
    void getEndpoints_mutable() {
        properties.getEndpoints().put("custom-service",
                new InternalServiceEndpointsProperties.Endpoint("http://custom:1234"));
        assertThat(properties.baseUrl("custom-service")).isEqualTo("http://custom:1234");
    }
}
