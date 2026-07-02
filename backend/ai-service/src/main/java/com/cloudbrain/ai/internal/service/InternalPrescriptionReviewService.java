package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse.AllergyRisk;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse.Interaction;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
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

    public InternalPrescriptionReviewService(LlmClientService llmClientService,
                                             PrescriptionReviewPromptBuilder promptBuilder,
                                             PrescriptionReviewResponseParser responseParser,
                                             AiCallLogService aiCallLogService) {
        this.llmClientService = llmClientService;
        this.promptBuilder = promptBuilder;
        this.responseParser = responseParser;
        this.aiCallLogService = aiCallLogService;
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
                    System.currentTimeMillis() - startedAt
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
                System.currentTimeMillis() - startedAt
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

        String riskLevel = highRisk ? "高风险" : (midRisk ? "中风险" : "低风险");
        return new RuleScan(riskLevel, interactions, allergyRisks);
    }

    private InternalAiPrescriptionCheckResponse buildRuleResponse(RuleScan rule) {
        String riskLevel = rule.riskLevel();
        boolean allowSubmit = !"高风险".equals(riskLevel);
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
        return new InternalAiPrescriptionCheckResponse(
                riskLevel,
                reviewResult,
                suggestion,
                rule.interactions(),
                rule.allergyRisks(),
                false,
                true,
                allowSubmit
        );
    }

    private InternalAiPrescriptionCheckResponse merge(InternalAiPrescriptionCheckResponse llm, RuleScan rule) {
        String riskLevel = higherRisk(llm.riskLevel(), rule.riskLevel());
        List<Interaction> interactions = mergeInteractions(llm.interactions(), rule.interactions());
        List<AllergyRisk> allergyRisks = mergeAllergyRisks(llm.allergyRisks(), rule.allergyRisks());
        boolean allowSubmit = llm.allowSubmit() && !"高风险".equals(riskLevel);
        String reviewResult = "高风险".equals(riskLevel) ? "审核未通过"
                : "中风险".equals(riskLevel) ? "审核通过，有注意事项"
                : (llm.reviewResult() == null || llm.reviewResult().isBlank() ? "审核通过" : llm.reviewResult());
        return new InternalAiPrescriptionCheckResponse(
                riskLevel,
                reviewResult,
                llm.reviewSuggestion(),
                interactions,
                allergyRisks,
                true,
                !rule.empty(),
                allowSubmit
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

    private record RuleScan(String riskLevel, List<Interaction> interactions, List<AllergyRisk> allergyRisks) {
        boolean empty() {
            return (interactions == null || interactions.isEmpty())
                    && (allergyRisks == null || allergyRisks.isEmpty());
        }
    }
}
