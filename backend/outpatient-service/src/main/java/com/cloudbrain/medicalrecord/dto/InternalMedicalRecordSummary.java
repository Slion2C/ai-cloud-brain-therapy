package com.cloudbrain.medicalrecord.dto;

import com.cloudbrain.medicalrecord.domain.MedicalRecord;

import java.time.LocalDateTime;

public record InternalMedicalRecordSummary(
        Long recordId,
        Long patientId,
        Long registrationId,
        String chiefComplaint,
        String diagnosis,
        String treatmentAdvice,
        Boolean aiGenerated,
        Boolean doctorConfirmed,
        LocalDateTime visitTime
) {
    public static InternalMedicalRecordSummary from(MedicalRecord record) {
        return new InternalMedicalRecordSummary(
                record.getId(),
                record.getPatient().getId(),
                record.getRegistration() == null ? null : record.getRegistration().getId(),
                record.getChiefComplaint(),
                record.getDiagnosis(),
                record.getTreatmentAdvice(),
                record.getAiGenerated(),
                record.getDoctorConfirmed(),
                record.getVisitTime()
        );
    }
}
