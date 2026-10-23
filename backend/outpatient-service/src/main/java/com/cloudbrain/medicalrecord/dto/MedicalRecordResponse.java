package com.cloudbrain.medicalrecord.dto;

import com.cloudbrain.medicalrecord.domain.MedicalRecord;

import java.time.LocalDateTime;

public record MedicalRecordResponse(
        Long recordId,
        Long registrationId,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String diagnosis,
        String treatmentAdvice,
        Boolean aiGenerated,
        Boolean doctorConfirmed,
        Long departmentId,
        String departmentName,
        Long doctorId,
        String doctorName,
        String doctorTitle,
        LocalDateTime visitTime,
        LocalDateTime createdAt,
        String diagnosisCode,
        String diagnosisCodeSystem
) {
    public static MedicalRecordResponse of(MedicalRecord record) {
        return new MedicalRecordResponse(
                record.getId(),
                record.getRegistration() == null ? null : record.getRegistration().getId(),
                record.getChiefComplaint(),
                record.getPresentIllness(),
                record.getPastHistory(),
                record.getPhysicalExam(),
                record.getDiagnosis(),
                record.getTreatmentAdvice(),
                record.getAiGenerated(),
                record.getDoctorConfirmed(),
                record.getDepartment() == null ? null : record.getDepartment().getId(),
                record.getDepartment() == null ? null : record.getDepartment().getName(),
                record.getDoctor() == null ? null : record.getDoctor().getId(),
                record.getDoctor() == null ? null : record.getDoctor().getName(),
                record.getDoctor() == null ? null : record.getDoctor().getTitle(),
                record.getVisitTime(),
                record.getCreatedAt(),
                record.getDiagnosisCode(),
                record.getDiagnosisCodeSystem()
        );
    }
}
