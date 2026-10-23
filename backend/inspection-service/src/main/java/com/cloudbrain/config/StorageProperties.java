package com.cloudbrain.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "cloudbrain.storage")
public class StorageProperties {

    private final Minio minio = new Minio();

    public Minio getMinio() {
        return minio;
    }

    public static class Minio {
        private boolean enabled = false;
        private String endpoint = "http://localhost:9000";
        private String publicEndpoint = "";
        private String accessKey = "minioadmin";
        private String secretKey = "minioadmin";
        private String region = "us-east-1";
        private String examBucket = "exam-attachments";
        private String labBucket = "lab-attachments";
        public String getLabBucket(){return labBucket;}
        public void setLabBucket(String value){labBucket=value;}
        private int presignedUploadExpiryMinutes = 15;
        private int presignedDownloadExpiryMinutes = 60;
        private long maxFileSizeBytes = 50L * 1024 * 1024;
        private List<String> allowedMimeTypes = new ArrayList<>(List.of(
                "image/jpeg",
                "image/png",
                "image/webp",
                "application/pdf"
        ));

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getEndpoint() { return endpoint; }
        public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

        public String getPublicEndpoint() { return publicEndpoint; }
        public void setPublicEndpoint(String publicEndpoint) { this.publicEndpoint = publicEndpoint; }

        public String getAccessKey() { return accessKey; }
        public void setAccessKey(String accessKey) { this.accessKey = accessKey; }

        public String getSecretKey() { return secretKey; }
        public void setSecretKey(String secretKey) { this.secretKey = secretKey; }

        public String getRegion() { return region; }
        public void setRegion(String region) { this.region = region; }

        public String getExamBucket() { return examBucket; }
        public void setExamBucket(String examBucket) { this.examBucket = examBucket; }

        public int getPresignedUploadExpiryMinutes() { return presignedUploadExpiryMinutes; }
        public void setPresignedUploadExpiryMinutes(int minutes) { this.presignedUploadExpiryMinutes = minutes; }

        public int getPresignedDownloadExpiryMinutes() { return presignedDownloadExpiryMinutes; }
        public void setPresignedDownloadExpiryMinutes(int minutes) { this.presignedDownloadExpiryMinutes = minutes; }

        public long getMaxFileSizeBytes() { return maxFileSizeBytes; }
        public void setMaxFileSizeBytes(long maxFileSizeBytes) { this.maxFileSizeBytes = maxFileSizeBytes; }

        public List<String> getAllowedMimeTypes() { return allowedMimeTypes; }
        public void setAllowedMimeTypes(List<String> allowedMimeTypes) { this.allowedMimeTypes = allowedMimeTypes; }

        public String resolvedPublicEndpoint() {
            return publicEndpoint == null || publicEndpoint.isBlank() ? endpoint : publicEndpoint;
        }
    }
}
