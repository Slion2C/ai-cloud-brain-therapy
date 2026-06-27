package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class InternalPrescriptionReviewService {

    public InternalAiPrescriptionCheckResponse review(InternalAiPrescriptionCheckRequest request) {
        List<InternalAiPrescriptionCheckResponse.Interaction> interactions = new ArrayList<>();
        List<String> drugNames = request.items() == null
                ? List.of()
                : request.items().stream()
                .map(InternalAiPrescriptionCheckRequest.Item::drugName)
                .map(this::normalize)
                .toList();
        String allergy = normalize(request.allergyHistory());

        boolean highRisk = false;
        boolean midRisk = false;
        for (String drugName : drugNames) {
            if (!allergy.isBlank() && !drugName.isBlank() && (allergy.contains(drugName) || drugName.contains(allergy))) {
                highRisk = true;
                interactions.add(new InternalAiPrescriptionCheckResponse.Interaction(
                        "high", "患者过敏史与药品存在直接命中风险：" + drugName));
            }
            if (drugName.contains("青霉素") && allergy.contains("青霉素")) {
                highRisk = true;
                interactions.add(new InternalAiPrescriptionCheckResponse.Interaction(
                        "high", "患者有青霉素过敏史，不建议开具青霉素相关药品"));
            }
        }

        boolean hasMannitol = drugNames.stream().anyMatch(name -> name.contains("甘露醇"));
        boolean hasTranexamic = drugNames.stream().anyMatch(name -> name.contains("氨甲环酸"));
        if (hasMannitol && hasTranexamic) {
            midRisk = true;
            interactions.add(new InternalAiPrescriptionCheckResponse.Interaction(
                    "mid", "甘露醇与氨甲环酸联用时建议监测肾功能和凝血风险"));
        }

        if (highRisk) {
            return new InternalAiPrescriptionCheckResponse(
                    "高风险",
                    "审核未通过",
                    "处方存在明确过敏或禁忌风险，建议返回修改后重新审核。",
                    interactions,
                    false,
                    true,
                    false
            );
        }
        if (midRisk) {
            return new InternalAiPrescriptionCheckResponse(
                    "中风险",
                    "审核通过，有注意事项",
                    "处方可谨慎提交，建议医生结合患者病情并加强用药监测。",
                    interactions,
                    false,
                    true,
                    true
            );
        }
        return new InternalAiPrescriptionCheckResponse(
                "低风险",
                "审核通过",
                "处方整体合理，未发现明确过敏、禁忌或严重相互作用风险，请结合患者实际情况确认。",
                interactions,
                false,
                true,
                true
        );
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
