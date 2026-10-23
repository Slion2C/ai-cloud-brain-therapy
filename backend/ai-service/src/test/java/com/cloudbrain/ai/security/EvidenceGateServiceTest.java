package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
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

    @Test
    void claimContractRequiresReviewedVersionedSource() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "LAB_RESULT", "白细胞升高",
                "lab-1", "v2", "PENDING_REVIEW", "encounter-1", "order-1",
                "2026-10-09T10:00:00Z", "10^9/L", "SUPPORTED", "NONE");

        AiEvidenceSummary summary = service.evaluate("RAG", List.of(claim));

        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.REVIEW_REQUIRED);
        assertThat(summary.claimCount()).isEqualTo(1);
        assertThat(summary.validSourceCount()).isZero();
        assertThat(summary.reasonCodes()).contains("SOURCE_NOT_MEDICALLY_REVIEWED", "NO_VERIFIABLE_SOURCE");
    }

    @Test
    void reviewedClaimWithConflictIsReviewRequiredAndScopeMismatchBlocks() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "LAB_RESULT", "结果",
                "lab-1", "v2", "REVIEWED", "encounter-1", "order-1",
                null, null, "SUPPORTED", "CROSS_MODAL_CONFLICT");

        AiEvidenceSummary summary = service.evaluate("MIXED", List.of(claim), "other-encounter", "order-1");

        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.BLOCKED);
        assertThat(summary.reasonCodes()).contains("SOURCE_CONFLICT", "PATIENT_SCOPE_MISMATCH");
        assertThat(summary.validSourceCount()).isEqualTo(1);
    }

    @Test
    void revokedSourceIsBlocked() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "REPORT", "结论",
                "report-1", "v3", "REVOKED", "encounter-1", "order-1",
                null, null, "SUPPORTED", "NONE");

        AiEvidenceSummary summary = service.evaluate("RAG", List.of(claim));

        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.BLOCKED);
        assertThat(summary.reasonCodes()).contains("INVALID_SOURCE");
    }

    @Test
    void revokedSourceWithoutVersionRemainsBlocked() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "REPORT", "结论",
                "report-1", null, "REVOKED", "CURRENT_ENCOUNTER", "CURRENT_ORDER",
                null, null, "DIRECTLY_SUPPORTED", "NONE");

        AiEvidenceSummary summary = service.evaluate("RAG", List.of(claim));

        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.BLOCKED);
        assertThat(summary.reasonCodes()).contains("INVALID_SOURCE");
        assertThat(summary.reasonCodes()).doesNotContain("SOURCE_VERSION_MISSING");
    }

    @Test
    void localDateTimeObservedAtIsAcceptedForPersistedClinicalRecords() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "REPORT", "结论",
                "report-1", "v1", "REVIEWED", "CURRENT_ENCOUNTER", "CURRENT_ORDER",
                "2026-10-09T10:00:00", null, "DIRECTLY_SUPPORTED", "NONE");

        AiEvidenceSummary summary = service.evaluate("RAG", List.of(claim));

        assertThat(summary.reasonCodes()).doesNotContain("OBSERVED_AT_INVALID");
        assertThat(summary.gate()).isEqualTo(AiEvidenceSummary.READY_FOR_REVIEW);
    }

    @Test
    void extraGateReasonsDoNotDropClaimEdges() {
        AiEvidenceClaim claim = new AiEvidenceClaim("c1", "REPORT", "结论",
                "report-1", "v3", "REVIEWED", "CURRENT_ENCOUNTER", "CURRENT_ORDER",
                null, null, "SUPPORTED", "NONE");

        AiEvidenceSummary summary = service.evaluate("RAG", List.of(claim),
                List.of("IMAGE_QUALITY_LIMITATION"));

        assertThat(summary.reasonCodes()).contains("IMAGE_QUALITY_LIMITATION");
        assertThat(summary.claims()).containsExactly(claim);
    }

    @Test
    void opaqueReferencesDoNotExposeInternalIdentifiers() {
        String internalId = "registration-123456";
        String reference = AiEvidenceClaim.opaqueReference("triage", internalId);

        assertThat(reference).startsWith("triage-");
        assertThat(reference).doesNotContain(internalId);
        assertThat(reference).isEqualTo(AiEvidenceClaim.opaqueReference("triage", internalId));
    }
}
