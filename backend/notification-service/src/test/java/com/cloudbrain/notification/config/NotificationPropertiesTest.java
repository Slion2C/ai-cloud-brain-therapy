package com.cloudbrain.notification.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationPropertiesTest {

    @Test
    void defaultClusterValues() {
        var props = new NotificationProperties();
        assertThat(props.getCluster().isEnabled()).isTrue();
        assertThat(props.getCluster().getTopic()).isEqualTo("cloudbrain:notifications:broadcast");
    }

    @Test
    void defaultRetryValues() {
        var props = new NotificationProperties();
        assertThat(props.getRetry().getMaxAttempts()).isEqualTo(5);
        assertThat(props.getRetry().getScanIntervalSeconds()).isEqualTo(30);
    }

    @Test
    void setClusterValues() {
        var props = new NotificationProperties();
        props.getCluster().setEnabled(false);
        props.getCluster().setTopic("custom-topic");
        assertThat(props.getCluster().isEnabled()).isFalse();
        assertThat(props.getCluster().getTopic()).isEqualTo("custom-topic");
    }

    @Test
    void setRetryValues() {
        var props = new NotificationProperties();
        props.getRetry().setMaxAttempts(10);
        props.getRetry().setScanIntervalSeconds(60);
        assertThat(props.getRetry().getMaxAttempts()).isEqualTo(10);
        assertThat(props.getRetry().getScanIntervalSeconds()).isEqualTo(60);
    }
}
