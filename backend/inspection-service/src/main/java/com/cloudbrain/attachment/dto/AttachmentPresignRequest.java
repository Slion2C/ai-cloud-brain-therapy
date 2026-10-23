package com.cloudbrain.attachment.dto;

public record AttachmentPresignRequest(
        Long orderId,
        String fileType,
        String originalName,
        String mimeType,
        Long sizeBytes,
        String description
) {
}
