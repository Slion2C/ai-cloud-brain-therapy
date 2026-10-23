package com.cloudbrain.consultation.dto;

public record ConsultationSaveResponse(
        Long consultationId,
        String generateRecordTaskId
) {
}
