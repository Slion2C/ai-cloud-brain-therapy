package com.cloudbrain.prescription.service;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AiInternalClient.PrescriptionCheck;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.cloudbrain.prescription.dto.AllergyRiskResponse;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionInteractionResponse;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 处方审核：调 ai-service 的真实 LLM 端点，失败时降级到本地规则。
 * 本地规则同时也作为兜底/融合参考。
 */
@Service
public class PrescriptionReviewService {

    private static final Logger log = LoggerFactory.getLogger(PrescriptionReviewService.class);

    private final AiInternalClient aiInternalClient;

    public PrescriptionReviewService(AiInternalClient aiInternalClient) {
        this.aiInternalClient = aiInternalClient;
    }

    public PrescriptionCheckResponse review(String allergyHistory, PrescriptionCheckRequest request) {
        List<AiInternalClient.PrescriptionCheckRequest.Item> items = request.items().stream()
                .map(item -> new AiInternalClient.PrescriptionCheckRequest.Item(
                        item.drugName(), item.specification(), item.dosage(), item.frequency(),
                        item.usageMethod(), item.quantity(), item.notes()))
                .toList();

        AiInternalClient.PrescriptionCheckRequest aiRequest = new AiInternalClient.PrescriptionCheckRequest(
                request.patientId(),
                null,
                allergyHistory,
                request.diagnosis(),
                items
        );

        try {
            PrescriptionCheck ai = aiInternalClient.checkPrescription(aiRequest);
            if (ai != null) {
                return toResponse(ai);
            }
            log.warn("[PrescriptionReview] ai-service returned null, falling back to local rules");
        } catch (RuntimeException ex) {
            log.warn("[PrescriptionReview] ai-service call failed: {}, falling back to local rules", ex.getMessage());
        }
        return localRuleReview(allergyHistory, request);
    }

    private PrescriptionCheckResponse toResponse(PrescriptionCheck ai) {
        List<PrescriptionInteractionResponse> interactions = ai.interactions() == null ? List.of()
                : ai.interactions().stream()
                .map(i -> new PrescriptionInteractionResponse(i.level(), i.message()))
                .toList();
        List<AllergyRiskResponse> allergyRisks = ai.allergyRisks() == null ? List.of()
                : ai.allergyRisks().stream()
                .map(a -> new AllergyRiskResponse(a.drugName(), a.allergen(), a.description()))
                .toList();
        return new PrescriptionCheckResponse(
                ai.riskLevel(),
                ai.reviewResult(),
                ai.reviewSuggestion(),
                interactions,
                allergyRisks,
                ai.modelUsed(),
                ai.mockUsed(),
                ai.allowSubmit(),
                ai.evidenceSummary()
        );
    }

    private PrescriptionCheckResponse localRuleReview(String allergyHistory, PrescriptionCheckRequest request) {
        List<PrescriptionInteractionResponse> interactions = new ArrayList<>();
        List<AllergyRiskResponse> allergyRisks = new ArrayList<>();
        boolean highRisk = false;
        boolean midRisk = false;

        String allergy = normalize(allergyHistory);
        List<String> drugNames = request.items().stream()
                .map(PrescriptionItemRequest::drugName)
                .map(this::normalize)
                .toList();

        for (int i = 0; i < drugNames.size(); i++) {
            String drugName = drugNames.get(i);
            String originalDrugName = request.items().get(i).drugName();
            if (!allergy.isBlank() && !drugName.isBlank() && (allergy.contains(drugName) || drugName.contains(allergy))) {
                highRisk = true;
                interactions.add(new PrescriptionInteractionResponse("high", "患者过敏史与药品“" + originalDrugName + "”存在直接命中风险"));
                allergyRisks.add(new AllergyRiskResponse(originalDrugName, allergyHistory, "过敏史与药品名直接匹配"));
            }
            if (drugName.contains("青霉素") && allergy.contains("青霉素")) {
                highRisk = true;
                interactions.add(new PrescriptionInteractionResponse("high", "患者有青霉素过敏史，不建议开具青霉素相关药品"));
                allergyRisks.add(new AllergyRiskResponse(originalDrugName, "青霉素", "青霉素类交叉过敏风险"));
            }
        }

        boolean hasMannitol = drugNames.stream().anyMatch(name -> name.contains("甘露醇"));
        boolean hasTranexamic = drugNames.stream().anyMatch(name -> name.contains("氨甲环酸"));
        if (hasMannitol && hasTranexamic) {
            midRisk = true;
            interactions.add(new PrescriptionInteractionResponse("mid", "甘露醇与氨甲环酸联用时建议监测肾功能和凝血风险"));
        }

        if (highRisk) {
            return new PrescriptionCheckResponse(
                    "高风险",
                    "审核未通过",
                    "处方存在明确过敏或禁忌风险，建议返回修改后重新审核。",
                    interactions,
                    allergyRisks,
                    false,
                    false,
                    false,
                    fallbackEvidence()
            );
        }
        if (midRisk) {
            return new PrescriptionCheckResponse(
                    "中风险",
                    "待人工审核，有注意事项",
                    "规则发现潜在风险，但药品知识库不可用；完成药师或医生人工审核后才能提交。",
                    interactions,
                    allergyRisks,
                    false,
                    true,
                    false,
                    fallbackEvidence()
            );
        }
        return new PrescriptionCheckResponse(
                "低风险",
                "待人工审核",
                "当前未完成药品知识库核验，不能据此确认处方整体合理；完成人工审核后才能提交。",
                interactions,
                allergyRisks,
                false,
                false,
                false,
                fallbackEvidence()
        );
    }

    private AiEvidenceSummary fallbackEvidence() {
        return new AiEvidenceSummary(AiEvidenceSummary.REVIEW_REQUIRED, "RULE", 1, 0, 0,
                false, List.of("KNOWLEDGE_BASE_UNAVAILABLE"),
                AiEvidenceClaim.opaqueReference("prescription", UUID.randomUUID()),
                List.of(new AiEvidenceClaim("prescription-rule", "PRESCRIPTION_SAFETY",
                        "处方药品安全规则检查", null, null, "UNREVIEWED",
                        "CURRENT_PATIENT", "CURRENT_PRESCRIPTION", null, null, "UNKNOWN", "NONE")));
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
