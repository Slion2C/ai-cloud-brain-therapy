package com.cloudbrain.prescription.service;

import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionInteractionResponse;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class PrescriptionReviewService {

    private final AiCallLogService aiCallLogService;

    public PrescriptionReviewService(AiCallLogService aiCallLogService) {
        this.aiCallLogService = aiCallLogService;
    }

    public PrescriptionCheckResponse review(Patient patient, PrescriptionCheckRequest request) {
        long startedAt = System.currentTimeMillis();
        List<PrescriptionInteractionResponse> interactions = new ArrayList<>();
        boolean highRisk = false;
        boolean midRisk = false;

        String allergy = normalize(patient.getAllergyHistory());
        List<String> drugNames = request.items().stream()
                .map(PrescriptionItemRequest::drugName)
                .map(this::normalize)
                .toList();

        for (String drugName : drugNames) {
            if (!allergy.isBlank() && !drugName.isBlank() && (allergy.contains(drugName) || drugName.contains(allergy))) {
                highRisk = true;
                interactions.add(new PrescriptionInteractionResponse("high", "患者过敏史与药品“" + drugName + "”存在直接命中风险"));
            }
            if (drugName.contains("青霉素") && allergy.contains("青霉素")) {
                highRisk = true;
                interactions.add(new PrescriptionInteractionResponse("high", "患者有青霉素过敏史，不建议开具青霉素相关药品"));
            }
        }

        boolean hasMannitol = drugNames.stream().anyMatch(name -> name.contains("甘露醇"));
        boolean hasTranexamic = drugNames.stream().anyMatch(name -> name.contains("氨甲环酸"));
        if (hasMannitol && hasTranexamic) {
            midRisk = true;
            interactions.add(new PrescriptionInteractionResponse("mid", "甘露醇与氨甲环酸联用时建议监测肾功能和凝血风险"));
        }

        PrescriptionCheckResponse response;
        if (highRisk) {
            response = new PrescriptionCheckResponse(
                    "高风险",
                    "审核未通过",
                    "处方存在明确过敏或禁忌风险，建议返回修改后重新审核。",
                    interactions,
                    false,
                    false,
                    false,
                    fallbackEvidence()
            );
        } else if (midRisk) {
            response = new PrescriptionCheckResponse(
                    "中风险",
                    "待人工审核，有注意事项",
                    "规则发现潜在风险，但药品知识库不可用；完成药师或医生人工审核后才能提交。",
                    interactions,
                    false,
                    false,
                    false,
                    fallbackEvidence()
            );
        } else {
            response = new PrescriptionCheckResponse(
                    "低风险",
                    "待人工审核",
                    "当前未完成药品知识库核验，不能据此确认处方整体合理；完成人工审核后才能提交。",
                    interactions,
                    false,
                    true,
                    false,
                    fallbackEvidence()
            );
        }
        logBusinessResult(startedAt, patient, request, response);
        return response;
    }

    private AiEvidenceSummary fallbackEvidence() {
        return new AiEvidenceSummary(AiEvidenceSummary.REVIEW_REQUIRED, "RULE", 1, 0, 0,
                false, List.of("KNOWLEDGE_BASE_UNAVAILABLE"),
                AiEvidenceClaim.opaqueReference("prescription", UUID.randomUUID()),
                List.of(new AiEvidenceClaim("prescription-rule", "PRESCRIPTION_SAFETY",
                        "处方药品安全规则检查", null, null, "UNREVIEWED",
                        "CURRENT_PATIENT", "CURRENT_PRESCRIPTION", null, null, "UNKNOWN", "NONE")));
    }

    private void logBusinessResult(long startedAt,
                                   Patient patient,
                                   PrescriptionCheckRequest request,
                                   PrescriptionCheckResponse response) {
        aiCallLogService.log(
                "PRESCRIPTION_REVIEW",
                "RULE_BASED_REVIEW",
                response.modelUsed(),
                response.mockUsed(),
                false,
                "patientId=" + patient.getId() + "；诊断：" + value(request.diagnosis())
                        + "；药品：" + request.items().stream().map(PrescriptionItemRequest::drugName).toList(),
                "风险等级：" + response.riskLevel() + "；审核结果：" + response.reviewResult()
                        + "；建议：" + response.reviewSuggestion(),
                null,
                System.currentTimeMillis() - startedAt,
                response.evidenceSummary()
        );
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
