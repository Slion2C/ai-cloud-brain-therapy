package com.cloudbrain.prescription.service;

import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionInteractionResponse;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class PrescriptionReviewService {

    public PrescriptionCheckResponse review(String allergyHistory, PrescriptionCheckRequest request) {
        List<PrescriptionInteractionResponse> interactions = new ArrayList<>();
        boolean highRisk = false;
        boolean midRisk = false;

        String allergy = normalize(allergyHistory);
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

        if (highRisk) {
            return new PrescriptionCheckResponse(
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
            return new PrescriptionCheckResponse(
                    "中风险",
                    "审核通过，有注意事项",
                    "处方可谨慎提交，建议医生结合患者病情并加强用药监测。",
                    interactions,
                    false,
                    true,
                    true
            );
        }
        return new PrescriptionCheckResponse(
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
