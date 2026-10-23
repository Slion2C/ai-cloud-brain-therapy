package com.cloudbrain.training;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingCaseConsentRequestTest {
    @Test
    void consentLifecycleRecordsDecisionAndWithdrawal() {
        LocalDateTime now = LocalDateTime.now();
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(
                12L, 3, "hash", 8L, 4L, 5L, 6L,
                "[\"TEXT\",\"AI_PROCESSING\"]", TrainingCaseConsentRequest.TERMS_VERSION,
                9L, now, now.plusDays(7));

        request.consent();
        assertThat(request.getStatus()).isEqualTo(TrainingCaseConsentRequest.CONSENTED);
        assertThat(request.getDecidedAt()).isNotNull();

        request.withdraw();
        assertThat(request.getStatus()).isEqualTo(TrainingCaseConsentRequest.WITHDRAWN);
        assertThat(request.getWithdrawnAt()).isNotNull();
    }

    @Test
    void pendingRequestExpiresOnlyOnce() {
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(
                12L, 1, "hash", 8L, null, null, null,
                "[\"TEXT\"]", TrainingCaseConsentRequest.TERMS_VERSION,
                9L, LocalDateTime.now().minusDays(8), LocalDateTime.now().minusDays(1));

        request.expire();
        LocalDateTime decidedAt = request.getDecidedAt();
        request.expire();

        assertThat(request.getStatus()).isEqualTo(TrainingCaseConsentRequest.EXPIRED);
        assertThat(request.getDecidedAt()).isEqualTo(decidedAt);
    }

    @Test
    void consentedAuthorizationCanExpireAndCannotBeWithdrawnAfterward() {
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(
                12L, 1, "hash", 8L, null, null, null,
                "[\"TEXT\",\"AI_PROCESSING\"]", TrainingCaseConsentRequest.TERMS_VERSION,
                9L, LocalDateTime.now().minusDays(8), LocalDateTime.now().minusDays(1));

        request.consent();
        request.expire();
        request.withdraw();

        assertThat(request.getStatus()).isEqualTo(TrainingCaseConsentRequest.EXPIRED);
        assertThat(request.getWithdrawnAt()).isNull();
    }

    @Test
    void declineCannotBeRepeatedAsConsent() {
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(
                12L, 1, "hash", 8L, null, null, null,
                "[\"TEXT\"]", TrainingCaseConsentRequest.TERMS_VERSION,
                9L, LocalDateTime.now(), LocalDateTime.now().plusDays(7));

        request.decline("患者拒绝授权");
        request.consent();

        assertThat(request.getStatus()).isEqualTo(TrainingCaseConsentRequest.DECLINED);
    }
}

