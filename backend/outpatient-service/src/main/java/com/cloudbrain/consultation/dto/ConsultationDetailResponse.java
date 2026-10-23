package com.cloudbrain.consultation.dto;

import com.cloudbrain.consultation.domain.ConsultationRecord;

import java.time.LocalDateTime;

public record ConsultationDetailResponse(
        Long consultationId,
        Long registrationId,
        Long patientId,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String initialDiagnosis,
        String note,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ConsultationDetailResponse of(ConsultationRecord record) {
        return new ConsultationDetailResponse(
                record.getId(),
                record.getRegistration().getId(),
                record.getPatient().getId(),
                record.getChiefComplaint(),
                record.getPresentIllness(),
                record.getPastHistory(),
                record.getPhysicalExam(),
                record.getInitialDiagnosis(),
                record.getNote(),
                record.getStatus(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }
}
