package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class DrugSafetyToolService {

    @Tool(description = "Query allergy risks and drug interaction risks")
    public AiToolResult checkDrugSafety(AuthInternalClient.PatientSummary patient, List<String> drugNames) {
        String arguments = "patientId=" + (patient == null ? "" : patient.patientId())
                + "；drugNames=" + (drugNames == null ? List.of() : drugNames);
        if (patient == null) {
            return AiToolResult.failure("drug_safety_query", arguments, "患者不能为空");
        }
        if (drugNames == null || drugNames.isEmpty()) {
            return AiToolResult.failure("drug_safety_query", arguments, "药品列表不能为空");
        }
        String allergy = normalize(patient.allergyHistory());
        List<String> normalizedNames = drugNames.stream().map(this::normalize).toList();
        StringBuilder result = new StringBuilder();
        boolean riskFound = false;
        for (String drugName : normalizedNames) {
            if (!allergy.isBlank() && !drugName.isBlank() && (allergy.contains(drugName) || drugName.contains(allergy))) {
                riskFound = true;
                result.append("药品 ").append(drugName).append(" 与患者过敏史存在命中风险；");
            }
            if (drugName.contains("青霉素") && allergy.contains("青霉素")) {
                riskFound = true;
                result.append("患者有青霉素过敏史，不建议使用青霉素相关药品；");
            }
        }
        boolean hasMannitol = normalizedNames.stream().anyMatch(name -> name.contains("甘露醇"));
        boolean hasTranexamic = normalizedNames.stream().anyMatch(name -> name.contains("氨甲环酸"));
        if (hasMannitol && hasTranexamic) {
            riskFound = true;
            result.append("甘露醇与氨甲环酸联用时建议监测肾功能和凝血风险；");
        }
        if (!riskFound) {
            result.append("未发现当前规则库可识别的明确过敏或严重相互作用风险；仍需医生结合病情确认。");
        }
        return AiToolResult.success("drug_safety_query", arguments,
                "患者过敏史：" + value(patient.allergyHistory())
                        + "；当前用药：" + value(patient.currentMedication())
                        + "；药品：" + drugNames.stream().collect(Collectors.joining("、"))
                        + "；结论：" + result);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
