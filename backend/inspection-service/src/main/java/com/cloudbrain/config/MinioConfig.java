package com.cloudbrain.config;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "cloudbrain.storage.minio", name = "enabled", havingValue = "true")
public class MinioConfig {

    private static final Logger log = LoggerFactory.getLogger(MinioConfig.class);

    private final StorageProperties properties;

    public MinioConfig(StorageProperties properties) {
        this.properties = properties;
    }

    @Bean
    public MinioClients minioClients() {
        StorageProperties.Minio cfg = properties.getMinio();
        MinioClient internal = MinioClient.builder()
                .endpoint(cfg.getEndpoint())
                .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                .region(cfg.getRegion())
                .build();
        String publicEndpoint = cfg.resolvedPublicEndpoint();
        MinioClient presign = publicEndpoint.equals(cfg.getEndpoint())
                ? internal
                : MinioClient.builder()
                        .endpoint(publicEndpoint)
                        .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                        .region(cfg.getRegion())
                        .build();
        return new MinioClients(internal, presign);
    }

    @PostConstruct
    public void ensureBuckets() {
        StorageProperties.Minio cfg = properties.getMinio();
        try {
            MinioClient client = MinioClient.builder()
                    .endpoint(cfg.getEndpoint())
                    .credentials(cfg.getAccessKey(), cfg.getSecretKey())
                    .region(cfg.getRegion())
                    .build();
            for(String bucket:java.util.Set.of(cfg.getExamBucket(),cfg.getLabBucket())) {
                if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                    client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("Created MinIO bucket: {}", bucket);
                }
            }
        } catch (Exception e) {
            log.warn("MinIO bucket ensure failed at startup: {}",
                    com.cloudbrain.common.security.SensitiveDataRedactor.redact(e.getMessage()));
        }
    }

    public record MinioClients(MinioClient internal, MinioClient presign) {
    }
}
