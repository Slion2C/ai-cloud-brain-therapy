package com.cloudbrain.attachment.dto;

import com.cloudbrain.attachment.domain.ExamAttachment;

import java.time.LocalDateTime;

public record AttachmentResponse(
        Long id,
        Long orderId,
        Long patientId,
        Long uploadedBy,
        String fileType,
        String originalName,
        String mimeType,
        long sizeBytes,
        String status,
        String description,
        LocalDateTime createdAt,
        LocalDateTime confirmedAt,
        String downloadUrl
) {
    public static AttachmentResponse of(ExamAttachment attachment, String downloadUrl) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOrderId(),
                attachment.getPatientId(),
                attachment.getUploadedBy(),
                attachment.getFileType(),
                attachment.getOriginalName(),
                attachment.getMimeType(),
                attachment.getSizeBytes(),
                attachment.getStatus(),
                attachment.getDescription(),
                attachment.getCreatedAt(),
                attachment.getConfirmedAt(),
                downloadUrl
        );
    }
}
