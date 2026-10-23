package com.cloudbrain.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.notification")
public class NotificationProperties {

    private final Cluster cluster = new Cluster();
    private final Retry retry = new Retry();

    public Cluster getCluster() {
        return cluster;
    }

    public Retry getRetry() {
        return retry;
    }

    public static class Cluster {
        private boolean enabled = true;
        private String topic = "cloudbrain:notifications:broadcast";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getTopic() {
            return topic;
        }

        public void setTopic(String topic) {
            this.topic = topic;
        }
    }

    public static class Retry {
        private int maxAttempts = 5;
        private long scanIntervalSeconds = 30;

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public long getScanIntervalSeconds() {
            return scanIntervalSeconds;
        }

        public void setScanIntervalSeconds(long scanIntervalSeconds) {
            this.scanIntervalSeconds = scanIntervalSeconds;
        }
    }
}
