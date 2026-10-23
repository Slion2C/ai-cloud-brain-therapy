package com.cloudbrain.consultation.dto;

public record ConsultationSaveRequest(
        Long registrationId,
        Long patientId,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String initialDiagnosis,
        String note
) {
}
