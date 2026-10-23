package com.cloudbrain.ai.rag.dto;

import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.domain.DiseaseRule;

/**
 * One piece of knowledge an AI answer was built on, shown to the user next to the answer. reviewStatus is the
 * medical review state from the knowledge ledger (V56); UNREVIEWED is shown as such, never hidden.
 */
public record KnowledgeRef(String kind, Long id, String title, String source, String version, String reviewStatus) {

    public static KnowledgeRef of(RagDocumentHit hit) {
        return new KnowledgeRef("DOCUMENT", hit.documentId(), hit.title(), hit.source(), hit.version(), status(hit.reviewStatus()));
    }

    public static KnowledgeRef of(RagKnowledgeHit hit) {
        return new KnowledgeRef(hit.documentId() == null ? "TRIAGE_RULE" : "DOCUMENT",
                hit.documentId() == null ? hit.ragKnowledgeId() : hit.documentId(),
                hit.title(), hit.source(), hit.version(), status(hit.reviewStatus()));
    }

    public static KnowledgeRef of(DiseaseRule rule) {
        return new KnowledgeRef("DISEASE_RULE", rule.getId(), rule.getDiseaseName() + " 健康建议规则",
                rule.getSource(), rule.getVersion(), status(rule.getReviewStatus()));
    }

    public static KnowledgeRef of(ClinicalIndicatorRule rule) {
        return new KnowledgeRef("INDICATOR_RULE", rule.getId(), rule.getItemName() + " · " + rule.getIndicatorName() + " 解读规则",
                rule.getSource(), rule.getVersion(), status(rule.getReviewStatus()));
    }

    /** The code-side triage red flags (TriageRedFlags). */
    public static KnowledgeRef redFlagRules() {
        return new KnowledgeRef("CODE_RULE", null, "紧急警示信号规则", "系统内置规则，待临床人员复核", null, "UNREVIEWED");
    }

    private static String status(String value) {
        return value == null || value.isBlank() ? "UNREVIEWED" : value;
    }
}
