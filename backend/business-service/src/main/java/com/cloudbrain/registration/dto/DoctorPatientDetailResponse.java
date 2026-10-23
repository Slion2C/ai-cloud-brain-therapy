package com.cloudbrain.registration.dto;

import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.triage.dto.TriageResultResponse;

import java.util.List;

public record DoctorPatientDetailResponse(
        DoctorPatientInfoResponse patient,
        RegistrationResponse registration,
        TriageResultResponse triageResult,
        String riskReminder,
        List<MedicalRecordResponse> medicalRecords,
        List<PrescriptionResponse> prescriptions,
        VisitActionsResponse visitActions
) {
}
