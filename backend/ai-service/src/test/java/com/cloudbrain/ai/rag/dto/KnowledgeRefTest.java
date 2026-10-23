package com.cloudbrain.ai.rag.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Citations keep their review state; a missing state is shown as UNREVIEWED, never as reviewed. */
class KnowledgeRefTest {

    @Test
    void documentHitKeepsSourceVersionAndReviewState() {
        RagDocumentHit hit = new RagDocumentHit(7L, 3L, "LAB_CBC", "血常规指标核对规则", "内容", "repo:docs/lab-workflow.md#cbc",
                "2026-09-v1", "WORKFLOW_POLICY", 0.5, false, "REVIEWED");
        KnowledgeRef ref = KnowledgeRef.of(hit);
        assertThat(ref).isEqualTo(new KnowledgeRef("DOCUMENT", 3L, "血常规指标核对规则", "repo:docs/lab-workflow.md#cbc", "2026-09-v1", "REVIEWED"));
    }

    @Test
    void missingReviewStateCountsAsUnreviewed() {
        RagKnowledgeHit triage = new RagKnowledgeHit(1L, "TRIAGE", "胸闷", "胸闷胸痛分诊规则", "内容", "心内科", "中风险", 1, false);
        assertThat(KnowledgeRef.of(triage).kind()).isEqualTo("TRIAGE_RULE");
        assertThat(KnowledgeRef.of(triage).reviewStatus()).isEqualTo("UNREVIEWED");
        RagDocumentHit noState = new RagDocumentHit(1L, 2L, "GENERAL", "t", "c", "s", "v1", "GUIDELINE", 0.1, false, null);
        assertThat(KnowledgeRef.of(RagKnowledgeHit.of(noState))).extracting(KnowledgeRef::kind, KnowledgeRef::id, KnowledgeRef::reviewStatus)
                .containsExactly("DOCUMENT", 2L, "UNREVIEWED");
    }

    @Test
    void redFlagRulesAreMarkedAsNeedingClinicalReview() {
        assertThat(KnowledgeRef.redFlagRules().reviewStatus()).isEqualTo("UNREVIEWED");
        assertThat(KnowledgeRef.redFlagRules().source()).contains("待临床人员复核");
    }
}
