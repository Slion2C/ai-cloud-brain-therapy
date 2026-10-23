package com.cloudbrain.training;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TrainingConsentExpiryScheduler {
    private final TrainingCaseConsentService consents;

    public TrainingConsentExpiryScheduler(TrainingCaseConsentService consents) {
        this.consents = consents;
    }

    @Scheduled(fixedDelayString = "${cloudbrain.training.consent.expiry-scan-ms:3600000}")
    public void expire() {
        consents.expirePending();
    }
}
