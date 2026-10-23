package com.cloudbrain.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InternalGatewayAuthPropertiesTest {

    @Test
    void defaultValues_shouldBeConfigured() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getTrustedServiceName()).isEqualTo("gateway-service");
        assertThat(properties.getSharedSecret()).isEqualTo("cloudbrain-demo-internal-secret-please-change");
        assertThat(properties.getTimestampToleranceSeconds()).isEqualTo(300);
    }

    @Test
    void enabled_setterAndGetter_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setEnabled(false);
        assertThat(properties.isEnabled()).isFalse();

        properties.setEnabled(true);
        assertThat(properties.isEnabled()).isTrue();
    }

    @Test
    void trustedServiceName_setterAndGetter_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setTrustedServiceName("custom-gateway");
        assertThat(properties.getTrustedServiceName()).isEqualTo("custom-gateway");
    }

    @Test
    void sharedSecret_setterAndGetter_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setSharedSecret("new-shared-secret");
        assertThat(properties.getSharedSecret()).isEqualTo("new-shared-secret");
    }

    @Test
    void timestampToleranceSeconds_setterAndGetter_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setTimestampToleranceSeconds(600);
        assertThat(properties.getTimestampToleranceSeconds()).isEqualTo(600);
    }

    @Test
    void timestampToleranceSeconds_withZero_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setTimestampToleranceSeconds(0);
        assertThat(properties.getTimestampToleranceSeconds()).isZero();
    }

    @Test
    void timestampToleranceSeconds_withLargeValue_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setTimestampToleranceSeconds(86400);
        assertThat(properties.getTimestampToleranceSeconds()).isEqualTo(86400);
    }

    @Test
    void sharedSecret_withEmptyString_shouldWork() {
        InternalGatewayAuthProperties properties = new InternalGatewayAuthProperties();

        properties.setSharedSecret("");
        assertThat(properties.getSharedSecret()).isEmpty();
    }

    @Test
    void multipleInstances_areIndependent() {
        InternalGatewayAuthProperties props1 = new InternalGatewayAuthProperties();
        InternalGatewayAuthProperties props2 = new InternalGatewayAuthProperties();

        props1.setTrustedServiceName("gateway-1");
        props2.setTrustedServiceName("gateway-2");

        assertThat(props1.getTrustedServiceName()).isEqualTo("gateway-1");
        assertThat(props2.getTrustedServiceName()).isEqualTo("gateway-2");
    }
}
