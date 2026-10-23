package com.cloudbrain.healthadvice.service;

import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;

import java.util.Optional;

public record HealthAdviceContext(
        Optional<OutpatientInternalClient.MedicalRecordSummary> latestMedicalRecord,
        Optional<PrescriptionInternalClient.PrescriptionSummary> latestPrescription,
        Optional<InspectionInternalClient.ClinicalResultSummary> latestClinicalResult
) {
    public boolean hasClinicalData() {
        return latestMedicalRecord.isPresent()
                || latestPrescription.isPresent()
                || latestClinicalResult.isPresent();
    }
}
