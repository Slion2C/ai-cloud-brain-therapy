package com.cloudbrain.ai.internal.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;

public record InternalAiMedicalRecordResponse(
        Long consultationId,
        Long registrationId,
        Long patientId,
        String patientName,
        Integer age,
        String gender,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String diagnosis,
        String treatmentAdvice,
        boolean modelUsed,
        boolean mockUsed,
        AiEvidenceSummary evidenceSummary
) {
    /** Compatibility constructor for callers compiled before evidence metadata was added. */
    public InternalAiMedicalRecordResponse(Long consultationId, Long registrationId, Long patientId,
                                           String patientName, Integer age, String gender,
                                           String chiefComplaint, String presentIllness, String pastHistory,
                                           String physicalExam, String diagnosis, String treatmentAdvice,
                                           boolean modelUsed, boolean mockUsed) {
        this(consultationId, registrationId, patientId, patientName, age, gender, chiefComplaint,
                presentIllness, pastHistory, physicalExam, diagnosis, treatmentAdvice,
                modelUsed, mockUsed, null);
    }
}
