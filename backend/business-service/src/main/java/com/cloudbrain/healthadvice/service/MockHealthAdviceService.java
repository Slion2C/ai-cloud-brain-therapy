package com.cloudbrain.healthadvice.service;

import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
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

    public HealthAdviceResponse generate(HealthAdviceContext context) {
        List<String> dietAdvice = new ArrayList<>();
        List<String> lifestyleAdvice = new ArrayList<>();
        List<String> exerciseAdvice = new ArrayList<>();
        List<String> medicationNotes = new ArrayList<>();

        String sourceText = sourceText(context);
        List<DiseaseRule> diseaseRules = ruleMatchService.matchDiseaseRules(sourceText);
        List<ClinicalIndicatorRule> indicatorRules = context.latestExamResult()
                .map(exam -> ruleMatchService.matchIndicatorRules(resultType(exam), exam.getExamItem(),
                        join(exam.getSummary(), exam.getAbnormalFlags(), exam.getDoctorInterpretation(),
                                exam.getAiInterpretation())))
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
            List<String> drugNames = prescription.getItems().stream()
                    .map(PrescriptionItem::getDrugName)
                    .filter(name -> name != null && !name.isBlank())
                    .toList();
            if (!drugNames.isEmpty()) {
                medicationNotes.add("当前处方包含：" + String.join("、", drugNames) + "，请按处方频次服用。");
            }
            if (prescription.getReviewSuggestion() != null && !prescription.getReviewSuggestion().isBlank()) {
                medicationNotes.add("处方审核提示：" + prescription.getReviewSuggestion());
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
        );
    }

    private String sourceText(HealthAdviceContext context) {
        List<String> parts = new ArrayList<>();
        context.latestMedicalRecord().ifPresent(record -> {
            parts.add(record.getChiefComplaint());
            parts.add(record.getPresentIllness());
            parts.add(record.getDiagnosis());
            parts.add(record.getTreatmentAdvice());
        });
        context.latestPrescription().ifPresent(prescription -> {
            parts.add(prescription.getDiagnosis());
            parts.add(prescription.getReviewResult());
            parts.add(prescription.getReviewSuggestion());
            prescription.getItems().forEach(item -> parts.add(item.getDrugName()));
        });
        context.latestExamResult().ifPresent(exam -> {
            parts.add(exam.getExamItem());
            parts.add(exam.getSummary());
            parts.add(exam.getAbnormalFlags());
            parts.add(exam.getDoctorInterpretation());
            parts.add(exam.getAiInterpretation());
        });
        return join(parts.toArray(String[]::new));
    }

    private String resultType(ExamResult exam) {
        String type = exam.getExamType();
        return type != null && type.toUpperCase().contains("LAB") ? "LAB" : "EXAM";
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
        context.latestMedicalRecord().ifPresent(record -> basis.add("最近病历：" + safe(record.getDiagnosis(), record.getChiefComplaint())));
        context.latestPrescription().ifPresent(prescription -> basis.add("最近处方：" + safe(prescription.getPrescriptionNo(), prescription.getDiagnosis())));
        context.latestExamResult().ifPresent(exam -> basis.add("最近检查/检验结果：" + safe(exam.getExamItem(), exam.getSummary())));
        if (!diseaseRules.isEmpty()) {
            basis.add("命中疾病规则：" + diseaseRules.stream().map(DiseaseRule::getDiseaseName).distinct().reduce((a, b) -> a + "、" + b).orElse(""));
        }
        if (!indicatorRules.isEmpty()) {
            basis.add("命中指标规则：" + indicatorRules.stream().map(ClinicalIndicatorRule::getIndicatorName).distinct().reduce((a, b) -> a + "、" + b).orElse(""));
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
