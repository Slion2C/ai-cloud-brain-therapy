package com.cloudbrain.healthadvice.service;

import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.domain.DiseaseRule;
import com.cloudbrain.rule.service.ClinicalRuleMatchService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class MockHealthAdviceService {

    private final ClinicalRuleMatchService ruleMatchService;

    public MockHealthAdviceService(ClinicalRuleMatchService ruleMatchService) {
        this.ruleMatchService = ruleMatchService;
    }

    /** Text of the matched disease rules, given to the model as reference material (empty when nothing matches). */
    public String ruleText(HealthAdviceContext context) {
        StringBuilder out = new StringBuilder();
        int i = 1;
        for (DiseaseRule rule : ruleMatchService.matchDiseaseRules(sourceText(context))) {
            out.append("[规则").append(i++).append("] ").append(rule.getDiseaseName())
                    .append("；饮食：").append(safe(rule.getDietAdvice(), "-"))
                    .append("；生活：").append(safe(rule.getLifestyleAdvice(), "-"))
                    .append("；运动：").append(safe(rule.getExerciseAdvice(), "-"))
                    .append("；用药提示：").append(safe(rule.getMedicationNotes(), "-"))
                    .append("；复诊：").append(safe(rule.getFollowUpReminder(), "-")).append('\n');
        }
        return out.toString();
    }

    /** Disease and indicator rules that match the patient's latest records, as citations. */
    public java.util.List<com.cloudbrain.ai.rag.dto.KnowledgeRef> references(HealthAdviceContext context) {
        java.util.List<com.cloudbrain.ai.rag.dto.KnowledgeRef> refs = new ArrayList<>();
        ruleMatchService.matchDiseaseRules(sourceText(context)).forEach(rule -> refs.add(com.cloudbrain.ai.rag.dto.KnowledgeRef.of(rule)));
        context.latestClinicalResult().ifPresent(result -> ruleMatchService.matchIndicatorRules(result.resultType(), result.itemName(),
                        join(result.summary(), result.abnormalFlags(), result.doctorInterpretation(), result.aiInterpretation()))
                .forEach(rule -> refs.add(com.cloudbrain.ai.rag.dto.KnowledgeRef.of(rule))));
        return refs.stream().distinct().toList();
    }

    public HealthAdviceResponse generate(HealthAdviceContext context) {
        List<String> dietAdvice = new ArrayList<>();
        List<String> lifestyleAdvice = new ArrayList<>();
        List<String> exerciseAdvice = new ArrayList<>();
        List<String> medicationNotes = new ArrayList<>();

        String sourceText = sourceText(context);
        List<DiseaseRule> diseaseRules = ruleMatchService.matchDiseaseRules(sourceText);
        List<ClinicalIndicatorRule> indicatorRules = context.latestClinicalResult()
                .map(result -> ruleMatchService.matchIndicatorRules(result.resultType(), result.itemName(),
                        join(result.summary(), result.abnormalFlags(), result.doctorInterpretation(),
                                result.aiInterpretation())))
                .orElseGet(List::of);

        dietAdvice.add("饮食以清淡、易消化为主，减少高盐、高油和辛辣刺激食物。");
        lifestyleAdvice.add("保持规律作息，避免熬夜，记录症状变化和可能诱发因素。");
        exerciseAdvice.add("症状稳定时可进行低强度有氧运动，如散步或舒缓拉伸。");
        medicationNotes.add("按医嘱用药，不自行增减剂量或提前停药。");

        for (DiseaseRule rule : diseaseRules) {
            addIfPresent(dietAdvice, rule.getDietAdvice());
            addIfPresent(lifestyleAdvice, rule.getLifestyleAdvice());
            addIfPresent(exerciseAdvice, rule.getExerciseAdvice());
            addIfPresent(medicationNotes, rule.getMedicationNotes());
        }

        for (ClinicalIndicatorRule rule : indicatorRules) {
            addIfPresent(lifestyleAdvice, rule.getExplanation());
            addIfPresent(medicationNotes, rule.getSuggestion());
        }

        context.latestPrescription().ifPresent(prescription -> {
            if (prescription.prescriptionNo() != null && !prescription.prescriptionNo().isBlank()) {
                medicationNotes.add("当前存在处方 " + prescription.prescriptionNo() + "，请按处方说明和医嘱用药。");
            }
            if (prescription.reviewRiskLevel() != null && !prescription.reviewRiskLevel().isBlank()) {
                medicationNotes.add("处方审核风险等级：" + prescription.reviewRiskLevel() + "，如用药后不适请及时就医。");
            }
        });

        String followUpReminder = diseaseRules.stream()
                .map(DiseaseRule::getFollowUpReminder)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(context.hasClinicalData()
                        ? "如症状持续、加重或出现明显不适，请按医嘱及时复诊。"
                        : "当前暂无近期诊疗数据，建议完善病历、检查结果或先进行在线分诊。");

        return new HealthAdviceResponse(
                distinct(dietAdvice),
                distinct(lifestyleAdvice),
                distinct(exerciseAdvice),
                distinct(medicationNotes),
                followUpReminder,
                basisSummary(context, diseaseRules, indicatorRules),
                false,
                true,
                LocalDateTime.now()
        ).withReferences(references(context));
    }

    private String sourceText(HealthAdviceContext context) {
        List<String> parts = new ArrayList<>();
        context.latestMedicalRecord().ifPresent(record -> {
            parts.add(record.chiefComplaint());
            parts.add(record.diagnosis());
            parts.add(record.treatmentAdvice());
        });
        context.latestPrescription().ifPresent(prescription -> {
            parts.add(prescription.diagnosis());
            parts.add(prescription.reviewRiskLevel());
            parts.add(prescription.status());
        });
        context.latestClinicalResult().ifPresent(result -> {
            parts.add(result.resultType());
            parts.add(result.itemName());
            parts.add(result.summary());
            parts.add(result.abnormalFlags());
            parts.add(result.doctorInterpretation());
            parts.add(result.aiInterpretation());
        });
        return join(parts.toArray(String[]::new));
    }

    private void addIfPresent(List<String> values, String value) {
        if (value != null && !value.isBlank()) {
            values.add(value);
        }
    }

    private List<String> distinct(List<String> values) {
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .limit(6)
                .toList();
    }

    private String basisSummary(HealthAdviceContext context, List<DiseaseRule> diseaseRules,
                                List<ClinicalIndicatorRule> indicatorRules) {
        List<String> basis = new ArrayList<>();
        context.latestMedicalRecord().ifPresent(record ->
                basis.add("最近病历：" + safe(record.diagnosis(), record.chiefComplaint())));
        context.latestPrescription().ifPresent(prescription ->
                basis.add("最近处方：" + safe(prescription.prescriptionNo(), prescription.diagnosis())));
        context.latestClinicalResult().ifPresent(result ->
                basis.add("最近检查/检验结果：" + safe(result.itemName(), result.summary())));
        if (!diseaseRules.isEmpty()) {
            basis.add("命中疾病规则：" + diseaseRules.stream()
                    .map(DiseaseRule::getDiseaseName)
                    .distinct()
                    .reduce((a, b) -> a + "、" + b)
                    .orElse(""));
        }
        if (!indicatorRules.isEmpty()) {
            basis.add("命中指标规则：" + indicatorRules.stream()
                    .map(ClinicalIndicatorRule::getIndicatorName)
                    .distinct()
                    .reduce((a, b) -> a + "、" + b)
                    .orElse(""));
        }
        if (basis.isEmpty()) {
            return "当前暂无近期病历、处方或检查/检验结果，已生成通用基础建议。";
        }
        return "基于" + String.join("；", basis) + "生成。";
    }

    private String safe(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return fallback == null || fallback.isBlank() ? "暂无摘要" : fallback;
    }

    private String join(String... values) {
        List<String> parts = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                parts.add(value);
            }
        }
        return String.join(" ", parts);
    }
}
