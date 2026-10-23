package com.cloudbrain.registration.service;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.triage.TriageContracts;
import com.cloudbrain.registration.domain.Registration;
import org.springframework.stereotype.Component;

import java.util.List;

/** The confirmed pre-visit triage linked to a registration, as text for the medical-record prompt; empty when none. */
@Component
public class TriageForPrompt {
    private final AiInternalClient ai;

    public TriageForPrompt(AiInternalClient ai) {
        this.ai = ai;
    }

    public String summary(Registration registration) {
        if (registration == null || registration.getTriageResultId() == null || registration.getPatient() == null) return "";
        try {
            List<TriageContracts.Handoff> found = ai.triageHandoffs(List.of(new TriageContracts.Ref(registration.getTriageResultId(), registration.getPatient().getId())));
            return found == null ? "" : found.stream().filter(TriageContracts.Handoff::confirmed).findFirst().map(TriageContracts.Handoff::promptSummary).orElse("");
        } catch (RuntimeException e) {
            return "";
        }
    }
}
