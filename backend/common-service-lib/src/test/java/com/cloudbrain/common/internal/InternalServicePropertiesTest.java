package com.cloudbrain.common.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("InternalServiceProperties unit tests")
class InternalServicePropertiesTest {

    private InternalServiceProperties properties;

    @BeforeEach
    void setUp() {
        properties = new InternalServiceProperties();
    }

    @Test
    @DisplayName("default values are set correctly")
    void defaultValues() {
        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getServiceName()).isEqualTo("unknown-service");
        assertThat(properties.getSignatureSecret()).isEqualTo("cloudbrain-internal-demo-secret-please-change");
        assertThat(properties.getCurrentKeyId()).isEqualTo("current");
        assertThat(properties.getMaxSkewSeconds()).isEqualTo(300);
        assertThat(properties.getAllowedServices()).contains(
                "gateway-service", "auth-service", "ai-service", "notification-service",
                "registration-service", "outpatient-service", "prescription-service",
                "inspection-service", "admin-service"
        );
    }

    @Test
    @DisplayName("getCurrentSignatureSecret falls back to signatureSecret when currentSignatureSecret is null")
    void getCurrentSignatureSecret_fallbackWhenNull() {
        properties.setCurrentSignatureSecret(null);
        assertThat(properties.getCurrentSignatureSecret())
                .isEqualTo(properties.getSignatureSecret());
    }

    @Test
    @DisplayName("getCurrentSignatureSecret falls back to signatureSecret when currentSignatureSecret is blank")
    void getCurrentSignatureSecret_fallbackWhenBlank() {
        properties.setCurrentSignatureSecret("  ");
        assertThat(properties.getCurrentSignatureSecret())
                .isEqualTo(properties.getSignatureSecret());
    }

    @Test
    @DisplayName("getCurrentSignatureSecret returns currentSignatureSecret when set")
    void getCurrentSignatureSecret_returnsExplicitValue() {
        properties.setCurrentSignatureSecret("custom-secret");
        assertThat(properties.getCurrentSignatureSecret()).isEqualTo("custom-secret");
    }

    @Test
    @DisplayName("getCurrentSignatureSecret returns fallback when currentSignatureSecret is empty")
    void getCurrentSignatureSecret_fallbackWhenEmpty() {
        properties.setCurrentSignatureSecret("");
        assertThat(properties.getCurrentSignatureSecret())
                .isEqualTo(properties.getSignatureSecret());
    }

    @Test
    @DisplayName("setter and getter for serviceName")
    void serviceName() {
        properties.setServiceName("my-service");
        assertThat(properties.getServiceName()).isEqualTo("my-service");
    }

    @Test
    @DisplayName("setter and getter for enabled")
    void enabled() {
        properties.setEnabled(false);
        assertThat(properties.isEnabled()).isFalse();

        properties.setEnabled(true);
        assertThat(properties.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("setter and getter for currentKeyId")
    void currentKeyId() {
        properties.setCurrentKeyId("custom-key");
        assertThat(properties.getCurrentKeyId()).isEqualTo("custom-key");
    }

    @Test
    @DisplayName("setter and getter for previousKeyId")
    void previousKeyId() {
        assertThat(properties.getPreviousKeyId()).isNull();
        properties.setPreviousKeyId("prev-key");
        assertThat(properties.getPreviousKeyId()).isEqualTo("prev-key");
    }

    @Test
    @DisplayName("setter and getter for previousSignatureSecret")
    void previousSignatureSecret() {
        assertThat(properties.getPreviousSignatureSecret()).isNull();
        properties.setPreviousSignatureSecret("prev-secret");
        assertThat(properties.getPreviousSignatureSecret()).isEqualTo("prev-secret");
    }

    @Test
    @DisplayName("setter and getter for maxSkewSeconds")
    void maxSkewSeconds() {
        properties.setMaxSkewSeconds(600);
        assertThat(properties.getMaxSkewSeconds()).isEqualTo(600);
    }

    @Test
    @DisplayName("setter and getter for allowedServices")
    void allowedServices() {
        String[] services = new String[]{"service-a", "service-b"};
        properties.setAllowedServices(services);
        assertThat(properties.getAllowedServices()).containsExactly("service-a", "service-b");
    }

    @Test
    @DisplayName("setter and getter for signatureSecret")
    void signatureSecret() {
        properties.setSignatureSecret("new-secret");
        assertThat(properties.getSignatureSecret()).isEqualTo("new-secret");
    }
}
