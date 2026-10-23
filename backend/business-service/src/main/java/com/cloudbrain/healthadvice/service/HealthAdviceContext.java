package com.cloudbrain.healthadvice.service;

import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.prescription.domain.Prescription;

import java.util.Optional;

public record HealthAdviceContext(
        Optional<MedicalRecord> latestMedicalRecord,
        Optional<Prescription> latestPrescription,
        Optional<ExamResult> latestExamResult
) {
    public boolean hasClinicalData() {
        return latestMedicalRecord.isPresent()
                || latestPrescription.isPresent()
                || latestExamResult.isPresent();
    }
}
