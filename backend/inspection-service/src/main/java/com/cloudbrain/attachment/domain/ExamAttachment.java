package com.cloudbrain.attachment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "exam_attachment")
public class ExamAttachment {

    public static final String STATUS_CREATED = "CREATED";
    public static final String STATUS_READY = "READY";
    public static final String STATUS_DELETED = "DELETED";

    public static final String FILE_TYPE_ECG = "ECG";
    public static final String FILE_TYPE_CT = "CT";
    public static final String FILE_TYPE_MRI = "MRI";
    public static final String FILE_TYPE_ULTRASOUND = "ULTRASOUND";
    public static final String FILE_TYPE_XRAY = "XRAY";
    public static final String FILE_TYPE_PDF = "PDF";
    public static final String FILE_TYPE_IMAGE = "IMAGE";
    public static final String FILE_TYPE_OTHER = "OTHER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "uploaded_by", nullable = false)
    private Long uploadedBy;

    @Column(name = "file_type", nullable = false, length = 32)
    private String fileType;

    @Column(name = "bucket_name", nullable = false, length = 128)
    private String bucketName;

    @Column(name = "object_key", nullable = false, length = 512)
    private String objectKey;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "mime_type", nullable = false, length = 128)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 20)
    private String status = STATUS_CREATED;

    @Column(length = 500)
    private String description;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    protected ExamAttachment() {
    }

    public ExamAttachment(Long orderId,
                          Long patientId,
                          Long uploadedBy,
                          String fileType,
                          String bucketName,
                          String objectKey,
                          String originalName,
                          String mimeType,
                          long sizeBytes,
                          String description) {
        this.orderId = orderId;
        this.patientId = patientId;
        this.uploadedBy = uploadedBy;
        this.fileType = fileType;
        this.bucketName = bucketName;
        this.objectKey = objectKey;
        this.originalName = originalName;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.description = description;
    }

    public void markReady(long actualSize) {
        this.status = STATUS_READY;
        this.sizeBytes = actualSize;
        this.confirmedAt = LocalDateTime.now();
    }

    public void seal(String key) { this.objectKey=key; }

    public void markDeleted() {
        this.status = STATUS_DELETED;
        this.deletedAt = LocalDateTime.now();
    }

    public boolean isReady() {
        return STATUS_READY.equals(status);
    }

    public boolean isDeleted() {
        return STATUS_DELETED.equals(status);
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getPatientId() { return patientId; }
    public Long getUploadedBy() { return uploadedBy; }
    public String getFileType() { return fileType; }
    public String getBucketName() { return bucketName; }
    public String getObjectKey() { return objectKey; }
    public String getOriginalName() { return originalName; }
    public String getMimeType() { return mimeType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getStatus() { return status; }
    public String getDescription() { return description; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
}
