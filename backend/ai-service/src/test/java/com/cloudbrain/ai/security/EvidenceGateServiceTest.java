package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceGateServiceTest {
    private final EvidenceGateService service = new EvidenceGateService();

    @Test
    void ruleEvidenceCanBePresentedForDoctorReview() {
        AiEvidenceSummary summary = service.evaluate("RULE", 1, 1, 1, false, List.of());
        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.READY_FOR_REVIEW);
        assertThat(summary.evidenceMode()).isEqualTo("RULE");
        assertThat(summary.traceId()).isNotBlank();
    }

    @Test
    void missingSourcesRequireReview() {
        AiEvidenceSummary summary = service.evaluate("NONE", 1, 0, 0, false, List.of("NO_RAG_SOURCE"));
        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.REVIEW_REQUIRED);
        assertThat(summary.reasonCodes()).contains("NO_RAG_SOURCE", "NO_VERIFIABLE_SOURCE", "UNSUPPORTED_CLAIM");
    }

    @Test
    void invalidSourceIsBlockedAndConflictIsRecorded() {
        AiEvidenceSummary summary = service.evaluate("MIXED", 2, 1, 1, true, List.of("INVALID_SOURCE"));
        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.BLOCKED);
        assertThat(summary.reasonCodes()).contains("INVALID_SOURCE", "SOURCE_CONFLICT", "UNSUPPORTED_CLAIM");
    }

    @Test
    void clampsMalformedClaimCountsAndUnknownModes() {
        AiEvidenceSummary summary = service.evaluate("future-mode", -1, 3, -2, false, List.of());
        assertThat(summary.evidenceMode()).isEqualTo("NONE");
        assertThat(summary.claimCount()).isZero();
        assertThat(summary.supportedClaimCount()).isZero();
        assertThat(summary.validSourceCount()).isZero();
        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.REVIEW_REQUIRED);
        assertThat(summary.reasonCodes()).contains("INVALID_CLAIM_COUNT");
    }
}
