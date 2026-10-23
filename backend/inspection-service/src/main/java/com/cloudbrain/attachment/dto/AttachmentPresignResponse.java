package com.cloudbrain.attachment.dto;

public record AttachmentPresignResponse(
        Long attachmentId,
        String uploadUrl,
        String objectKey,
        String bucketName,
        int expiryMinutes,
        String requiredContentType
) {
}
