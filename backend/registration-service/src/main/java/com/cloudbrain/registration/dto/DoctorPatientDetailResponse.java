package com.cloudbrain.registration.dto;

import com.cloudbrain.common.internal.client.OutpatientInternalClient.MedicalRecordSummary;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient.PrescriptionSummary;

import java.util.List;

public record DoctorPatientDetailResponse(
        DoctorPatientInfoResponse patient,
        RegistrationResponse registration,
        Object triageResult,
        String riskReminder,
        List<MedicalRecordSummary> medicalRecords,
        List<PrescriptionSummary> prescriptions,
        VisitActionsResponse visitActions
) {
}
