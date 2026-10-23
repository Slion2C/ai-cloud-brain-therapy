package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiEvidenceTraceServiceTest {
    @Test
    void traceKeepsOnlyStructuredRuleCodes() {
        AiEvidenceSummary summary = new EvidenceGateService().evaluate("RULE", 1, 1, 1, false, List.of());
        var trace = new AiEvidenceTraceService().create(summary, "rules-v3", List.of("RED_FLAG_CHEST", "患者原文"), 18);
        assertThat(trace.ruleHits()).containsExactly("RED_FLAG_CHEST");
        assertThat(trace.sourceCount()).isEqualTo(1);
        assertThat(trace.latencyMillis()).isEqualTo(18);
        assertThat(trace.reviewStatus()).isEqualTo("READY_FOR_REVIEW");
    }
}
