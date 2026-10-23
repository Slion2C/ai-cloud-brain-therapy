package com.cloudbrain.prescription.dto;

import java.util.List;

public record PrescriptionCreateRequest(
        Long registrationId,
        Long patientId,
        String diagnosis,
        List<PrescriptionItemRequest> items,
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        Boolean allowSubmit,
        Boolean modelUsed,
        Boolean mockUsed
) {
}
