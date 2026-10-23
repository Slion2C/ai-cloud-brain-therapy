package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse.AllergyRisk;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse.Interaction;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class InternalPrescriptionReviewService {

    private final LlmClientService llmClientService;
    private final PrescriptionReviewPromptBuilder promptBuilder;
    private final PrescriptionReviewResponseParser responseParser;
    private final AiCallLogService aiCallLogService;
    private final DrugKnowledgeRules drugKnowledge;
    private final EvidenceGateService evidenceGateService;

    public InternalPrescriptionReviewService(LlmClientService llmClientService,
                                             PrescriptionReviewPromptBuilder promptBuilder,
                                             PrescriptionReviewResponseParser responseParser,
                                             AiCallLogService aiCallLogService,
                                             DrugKnowledgeRules drugKnowledge,
                                             EvidenceGateService evidenceGateService) {
        this.llmClientService = llmClientService;
        this.promptBuilder = promptBuilder;
        this.responseParser = responseParser;
        this.aiCallLogService = aiCallLogService;
        this.drugKnowledge = drugKnowledge;
        this.evidenceGateService = evidenceGateService;
    }

    public InternalAiPrescriptionCheckResponse review(InternalAiPrescriptionCheckRequest request) {
        long startedAt = System.currentTimeMillis();
        RuleScan rule = runRules(request);

        String prompt = promptBuilder.build(request, rule.interactions(), rule.allergyRisks());
        var callResult = llmClientService.chat(prompt);
        PrescriptionReviewResponseParser.ParseResult parsed = responseParser.parse(callResult);

        if (!parsed.success()) {
            InternalAiPrescriptionCheckResponse fallback = buildRuleResponse(rule);
            aiCallLogService.log(
                    "PRESCRIPTION_REVIEW",
                    parsed.model(),
                    false,
                    true,
                    false,
                    requestSummary(request),
                    "降级到规则库：" + fallback.riskLevel(),
                    parsed.errorMessage(),
                    System.currentTimeMillis() - startedAt,
                    fallback.evidenceSummary()
            );
            return fallback;
        }

        InternalAiPrescriptionCheckResponse merged = merge(parsed.response(), rule);
        aiCallLogService.log(
                "PRESCRIPTION_REVIEW",
                parsed.model(),
                true,
                !rule.empty(),
                false,
                requestSummary(request),
                "LLM 审核：" + merged.riskLevel() + "；建议：" + truncate(merged.reviewSuggestion(), 100),
                null,
                System.currentTimeMillis() - startedAt,
                merged.evidenceSummary()
        );
        return merged;
    }

    private RuleScan runRules(InternalAiPrescriptionCheckRequest request) {
        List<Interaction> interactions = new ArrayList<>();
        List<AllergyRisk> allergyRisks = new ArrayList<>();
        boolean highRisk = false;
        boolean midRisk = false;

        String allergy = normalize(request.allergyHistory());
        List<InternalAiPrescriptionCheckRequest.Item> items = request.items() == null ? List.of() : request.items();

        for (InternalAiPrescriptionCheckRequest.Item item : items) {
            if (item == null || item.drugName() == null) continue;
            String drugNorm = normalize(item.drugName());
            String drugOriginal = item.drugName();
            if (!allergy.isBlank() && !drugNorm.isBlank()
                    && (allergy.contains(drugNorm) || drugNorm.contains(allergy))) {
                highRisk = true;
                interactions.add(new Interaction("high", "患者过敏史与药品“" + drugOriginal + "”存在直接命中风险"));
                allergyRisks.add(new AllergyRisk(drugOriginal, request.allergyHistory(), "过敏史与药品名直接匹配"));
            }
            if (drugNorm.contains("青霉素") && allergy.contains("青霉素")) {
                highRisk = true;
                interactions.add(new Interaction("high", "患者有青霉素过敏史，不建议开具青霉素相关药品"));
                allergyRisks.add(new AllergyRisk(drugOriginal, "青霉素", "青霉素类交叉过敏风险"));
            }
        }

        boolean hasMannitol = items.stream()
                .filter(i -> i != null && i.drugName() != null)
                .anyMatch(i -> normalize(i.drugName()).contains("甘露醇"));
        boolean hasTranexamic = items.stream()
                .filter(i -> i != null && i.drugName() != null)
                .anyMatch(i -> normalize(i.drugName()).contains("氨甲环酸"));
        if (hasMannitol && hasTranexamic) {
            midRisk = true;
            interactions.add(new Interaction("mid", "甘露醇与氨甲环酸联用时建议监测肾功能和凝血风险"));
        }

        // Pharmacist-maintained drug knowledge (V57): class allergy, contraindications, dose limits, interactions.
        DrugKnowledgeRules.Result kb;
        try { kb = drugKnowledge.check(request); }
        catch (RuntimeException e) { kb = new DrugKnowledgeRules.Result(List.of(), List.of(), 0, false); }
        for (DrugKnowledgeRules.Finding f : kb.findings()) {
            String note = "UNREVIEWED".equals(f.reviewStatus()) ? "（依据：" + f.source() + "，未经药师审核）" : "（依据：" + f.source() + "）";
            interactions.add(new Interaction(f.level(), f.message() + note));
            if ("high".equals(f.level())) highRisk = true;
            else if ("mid".equals(f.level())) midRisk = true;
        }

        String riskLevel = highRisk ? "高风险" : (midRisk ? "中风险" : "低风险");
        boolean medicallyReviewed = kb.findings().stream().allMatch(f -> "REVIEWED".equalsIgnoreCase(f.reviewStatus()));
        return new RuleScan(riskLevel, interactions, allergyRisks, coverage(kb), kb.knownDrugs(), kb.configured(), kb.unknownDrugs().size(), medicallyReviewed);
    }

    /** States plainly how much of the prescription the drug knowledge base actually covered. */
    static String coverage(DrugKnowledgeRules.Result kb) {
        if (!kb.configured()) return "药品知识库尚未配置，剂量、禁忌和相互作用未按药品说明书核对，请人工审核。";
        if (kb.unknownDrugs().isEmpty()) return "处方药品均已按药品知识库核对。";
        return "以下药品不在药品知识库中，未做剂量、禁忌和相互作用核对：" + String.join("、", kb.unknownDrugs()) + "。";
    }

    private InternalAiPrescriptionCheckResponse buildRuleResponse(RuleScan rule) {
        String riskLevel = rule.riskLevel();
        String reviewResult;
        String suggestion;
        switch (riskLevel) {
            case "高风险" -> {
                reviewResult = "审核未通过";
                suggestion = "处方存在明确过敏或禁忌风险，建议返回修改后重新审核。";
            }
            case "中风险" -> {
                reviewResult = "审核通过，有注意事项";
                suggestion = "处方可谨慎提交，建议医生结合患者病情并加强用药监测。";
            }
            default -> {
                reviewResult = "审核通过";
                suggestion = "处方整体合理，未发现明确过敏、禁忌或严重相互作用风险，请结合患者实际情况确认。";
            }
        }
        List<String> evidenceReasons = rule.knowledgeComplete()
                ? (rule.medicallyReviewed() ? List.of() : List.of("SOURCE_NOT_MEDICALLY_REVIEWED"))
                : List.of(rule.configured() ? "UNKNOWN_DRUG" : "KNOWLEDGE_BASE_UNAVAILABLE");
        AiEvidenceSummary evidence = prescriptionEvidence(rule, rule.knownDrugs() == 0 ? "NONE" : "RULE", evidenceReasons);
        boolean allowSubmit = !"高风险".equals(riskLevel) && !evidence.requiresReview();
        return new InternalAiPrescriptionCheckResponse(
                riskLevel,
                reviewResult,
                rule.coverage() + suggestion,
                rule.interactions(),
                rule.allergyRisks(),
                false,
                true,
                allowSubmit,
                evidence
        );
    }

    private InternalAiPrescriptionCheckResponse merge(InternalAiPrescriptionCheckResponse llm, RuleScan rule) {
        String riskLevel = higherRisk(llm.riskLevel(), rule.riskLevel());
        List<Interaction> interactions = mergeInteractions(llm.interactions(), rule.interactions());
        List<AllergyRisk> allergyRisks = mergeAllergyRisks(llm.allergyRisks(), rule.allergyRisks());
        String reviewResult = "高风险".equals(riskLevel) ? "审核未通过"
                : "中风险".equals(riskLevel) ? "审核通过，有注意事项"
                : (llm.reviewResult() == null || llm.reviewResult().isBlank() ? "审核通过" : llm.reviewResult());
        List<String> evidenceReasons = rule.knowledgeComplete()
                ? (rule.medicallyReviewed() ? List.of() : List.of("SOURCE_NOT_MEDICALLY_REVIEWED"))
                : List.of(rule.configured() ? "UNKNOWN_DRUG" : "KNOWLEDGE_BASE_UNAVAILABLE");
        AiEvidenceSummary evidence = prescriptionEvidence(rule, rule.knownDrugs() == 0 ? "NONE" : "MIXED", evidenceReasons);
        boolean allowSubmit = llm.allowSubmit() && !"高风险".equals(riskLevel) && !evidence.requiresReview();
        return new InternalAiPrescriptionCheckResponse(
                riskLevel,
                reviewResult,
                rule.coverage() + (llm.reviewSuggestion() == null ? "" : llm.reviewSuggestion()),
                interactions,
                allergyRisks,
                true,
                !rule.empty(),
                allowSubmit,
                evidence
        );
    }

    private List<Interaction> mergeInteractions(List<Interaction> llm, List<Interaction> rule) {
        Map<String, Interaction> seen = new LinkedHashMap<>();
        for (Interaction i : nullSafe(rule)) {
            if (i != null && i.message() != null) seen.put(i.message(), i);
        }
        for (Interaction i : nullSafe(llm)) {
            if (i != null && i.message() != null) seen.putIfAbsent(i.message(), i);
        }
        return new ArrayList<>(seen.values());
    }

    private AiEvidenceSummary prescriptionEvidence(RuleScan rule, String mode, List<String> reasons) {
        String sourceId = rule.knownDrugs() == 0 ? null : "drug-knowledge";
        String sourceVersion = rule.knowledgeComplete() ? "drug-knowledge-v1" : null;
        String reviewStatus = rule.medicallyReviewed() ? "SYSTEM_VALIDATED" : "UNREVIEWED";
        String support = rule.knowledgeComplete() ? "RULE_SUPPORTED" : "UNKNOWN";
        AiEvidenceClaim claim = new AiEvidenceClaim("prescription-rule", "PRESCRIPTION_SAFETY",
                "处方药品的过敏、禁忌和相互作用规则检查", sourceId, sourceVersion, reviewStatus,
                "CURRENT_PATIENT", "CURRENT_PRESCRIPTION", null, null, support, "NONE");
        return evidenceGateService.evaluate(mode, List.of(claim), reasons);
    }

    private List<AllergyRisk> mergeAllergyRisks(List<AllergyRisk> llm, List<AllergyRisk> rule) {
        Map<String, AllergyRisk> seen = new LinkedHashMap<>();
        for (AllergyRisk a : nullSafe(rule)) {
            if (a != null) seen.put(key(a), a);
        }
        for (AllergyRisk a : nullSafe(llm)) {
            if (a != null) seen.putIfAbsent(key(a), a);
        }
        return new ArrayList<>(seen.values());
    }

    private String key(AllergyRisk a) {
        return (a.drugName() == null ? "" : a.drugName()) + "|" + (a.allergen() == null ? "" : a.allergen());
    }

    private <T> List<T> nullSafe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private String higherRisk(String a, String b) {
        return score(a) >= score(b) ? a : b;
    }

    private int score(String risk) {
        if (risk == null) return 0;
        if (risk.contains("高")) return 3;
        if (risk.contains("中")) return 2;
        if (risk.contains("低")) return 1;
        return 0;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String requestSummary(InternalAiPrescriptionCheckRequest request) {
        StringBuilder sb = new StringBuilder("诊断：").append(request.diagnosis() == null ? "-" : request.diagnosis());
        sb.append("；过敏史：").append(request.allergyHistory() == null ? "-" : request.allergyHistory());
        sb.append("；药品数：").append(request.items() == null ? 0 : request.items().size());
        return truncate(sb.toString(), 500);
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record RuleScan(String riskLevel, List<Interaction> interactions, List<AllergyRisk> allergyRisks, String coverage,
                            int knownDrugs, boolean configured, int unknownDrugCount, boolean medicallyReviewed) {
        boolean empty() {
            return (interactions == null || interactions.isEmpty())
                    && (allergyRisks == null || allergyRisks.isEmpty());
        }
        boolean knowledgeComplete() {
            return configured && unknownDrugCount == 0;
        }
    }
}
