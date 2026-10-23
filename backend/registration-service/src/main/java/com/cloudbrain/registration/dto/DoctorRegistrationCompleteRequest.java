package com.cloudbrain.registration.dto;

public record DoctorRegistrationCompleteRequest(
        Long registrationId,
        String copilotSessionId,
        String confirmedDraftId,
        java.util.List<String> highRiskAlertIds
) {
}
