package com.cloudbrain.attachment.service;

import com.cloudbrain.config.MinioConfig;
import com.cloudbrain.config.StorageProperties;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
public class AttachmentStorageService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentStorageService.class);

    private final MinioConfig.MinioClients clients;
    private final StorageProperties properties;

    public AttachmentStorageService(MinioConfig.MinioClients clients, StorageProperties properties) {
        this.clients = clients;
        this.properties = properties;
    }

    public String presignedUploadUrl(String bucket, String objectKey, String contentType) {
        try {
            return clients.presign().getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.PUT)
                            .bucket(bucket)
                            .object(objectKey)
                            .expiry(properties.getMinio().getPresignedUploadExpiryMinutes(), TimeUnit.MINUTES)
                            .extraQueryParams(java.util.Map.of())
                            .build()
            );
        } catch (Exception e) {
            throw new StorageException("生成上传链接失败: " + e.getMessage(), e);
        }
    }

    public String presignedDownloadUrl(String bucket, String objectKey) {
        try {
            return clients.presign().getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(bucket)
                            .object(objectKey)
                            .expiry(properties.getMinio().getPresignedDownloadExpiryMinutes(), TimeUnit.MINUTES)
                            .build()
            );
        } catch (Exception e) {
            throw new StorageException("生成下载链接失败: " + e.getMessage(), e);
        }
    }

    public Optional<Long> statObjectSize(String bucket, String objectKey) {
        try {
            StatObjectResponse stat = clients.internal().statObject(
                    StatObjectArgs.builder().bucket(bucket).object(objectKey).build()
            );
            return Optional.of(stat.size());
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equals(e.errorResponse().code())) {
                return Optional.empty();
            }
            throw new StorageException("查询对象失败: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new StorageException("查询对象失败: " + e.getMessage(), e);
        }
    }

    public void deleteObject(String bucket, String objectKey) {
        try {
            clients.internal().removeObject(
                    RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build()
            );
        } catch (Exception e) {
            log.warn("MinIO 删除对象失败: bucket={}, key={}, err={}", bucket, objectKey, e.getMessage());
        }
    }

    public static class StorageException extends RuntimeException {
        public StorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
