package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.time.LocalDateTime;
import java.util.List;

public class OutpatientInternalClient extends AbstractInternalClient {

    public OutpatientInternalClient(InternalRestClientFactory restClientFactory,
                                    InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("outpatient-service"));
    }

    public List<MedicalRecordSummary> recentMedicalRecords(Long patientId, int limit) {
        return get("/internal/medical-records/patients/" + patientId + "/recent?limit=" + limit,
                new ParameterizedTypeReference<Result<List<MedicalRecordSummary>>>() {});
    }

    public MedicalRecordStatus registrationMedicalRecordStatus(Long registrationId) {
        return get("/internal/medical-records/registrations/" + registrationId + "/status",
                new ParameterizedTypeReference<Result<MedicalRecordStatus>>() {});
    }

    public record MedicalRecordSummary(Long recordId, Long patientId, Long registrationId, String chiefComplaint,
                                       String diagnosis, String treatmentAdvice, LocalDateTime visitTime) {
    }

    public record MedicalRecordStatus(Long registrationId, boolean hasMedicalRecord, Long currentMedicalRecordId) {
    }
}
