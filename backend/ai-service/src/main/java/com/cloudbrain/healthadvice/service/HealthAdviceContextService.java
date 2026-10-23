package com.cloudbrain.healthadvice.service;

import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class HealthAdviceContextService {

    private final OutpatientInternalClient outpatientInternalClient;
    private final PrescriptionInternalClient prescriptionInternalClient;
    private final InspectionInternalClient inspectionInternalClient;

    public HealthAdviceContextService(OutpatientInternalClient outpatientInternalClient,
                                      PrescriptionInternalClient prescriptionInternalClient,
                                      InspectionInternalClient inspectionInternalClient) {
        this.outpatientInternalClient = outpatientInternalClient;
        this.prescriptionInternalClient = prescriptionInternalClient;
        this.inspectionInternalClient = inspectionInternalClient;
    }

    @Transactional(readOnly = true)
    public HealthAdviceContext load(Patient patient) {
        Long patientId = patient.getId();
        return new HealthAdviceContext(
                outpatientInternalClient.recentMedicalRecords(patientId, 1).stream().findFirst(),
                prescriptionInternalClient.recentPrescriptions(patientId, 1).stream().findFirst(),
                inspectionInternalClient.recentClinicalResults(patientId, 1).stream().findFirst()
        );
    }

    HealthAdviceContext empty() {
        return new HealthAdviceContext(Optional.empty(), Optional.empty(), Optional.empty());
    }
}
