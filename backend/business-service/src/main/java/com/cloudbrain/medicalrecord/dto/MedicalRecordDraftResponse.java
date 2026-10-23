package com.cloudbrain.medicalrecord.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;

public record MedicalRecordDraftResponse(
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
    public MedicalRecordDraftResponse(Long consultationId, Long registrationId, Long patientId,
                                      String patientName, Integer age, String gender,
                                      String chiefComplaint, String presentIllness, String pastHistory,
                                      String physicalExam, String diagnosis, String treatmentAdvice,
                                      boolean modelUsed, boolean mockUsed) {
        this(consultationId, registrationId, patientId, patientName, age, gender, chiefComplaint,
                presentIllness, pastHistory, physicalExam, diagnosis, treatmentAdvice,
                modelUsed, mockUsed, null);
    }

    public MedicalRecordDraftResponse withEvidenceSummary(AiEvidenceSummary summary) {
        return new MedicalRecordDraftResponse(consultationId, registrationId, patientId, patientName,
                age, gender, chiefComplaint, presentIllness, pastHistory, physicalExam, diagnosis,
                treatmentAdvice, modelUsed, mockUsed, summary);
    }
}
