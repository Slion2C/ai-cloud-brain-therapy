package com.cloudbrain.prescription.dto;

import java.util.List;

public record PrescriptionCheckRequest(
        Long registrationId,
        Long patientId,
        String diagnosis,
        List<PrescriptionItemRequest> items
) {
}
