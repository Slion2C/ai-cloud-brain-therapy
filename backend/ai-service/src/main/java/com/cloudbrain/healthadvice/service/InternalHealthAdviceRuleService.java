package com.cloudbrain.healthadvice.service;

import com.cloudbrain.ai.internal.dto.InternalAiHealthAdviceRequest;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class InternalHealthAdviceRuleService {

    public HealthAdviceResponse generate(InternalAiHealthAdviceRequest request) {
        List<String> dietAdvice = new ArrayList<>();
        List<String> lifestyleAdvice = new ArrayList<>();
        List<String> exerciseAdvice = new ArrayList<>();
        List<String> medicationNotes = new ArrayList<>();

        dietAdvice.add("清淡饮食，减少高盐、高油和辛辣刺激食物摄入。");
        lifestyleAdvice.add("保持规律作息，记录症状变化，避免过度劳累。");
        exerciseAdvice.add("症状稳定时可进行低强度有氧运动，如散步或舒缓拉伸。");
        medicationNotes.add("按医嘱用药，不自行增减剂量或提前停药。");

        String source = join(request.chiefComplaint(), request.diagnosis(), request.treatmentAdvice(),
                request.prescriptionDiagnosis(), request.examSummary(), request.abnormalFlags(), request.doctorInterpretation());
        if (source.contains("血糖")) {
            dietAdvice.add("控制精制糖和高升糖指数食物摄入，必要时监测空腹及餐后血糖。");
            lifestyleAdvice.add("建议结合内分泌评估和复查结果调整健康管理方案。");
        }
        if (source.contains("白细胞") || source.contains("CRP") || source.contains("感染") || source.contains("炎症")) {
            dietAdvice.add("保证充足水分和优质蛋白摄入，避免饮酒。");
            lifestyleAdvice.add("关注体温、咳嗽、咽痛等感染相关症状变化。");
        }
        if (source.contains("胸闷") || source.contains("胸痛") || source.contains("心电图")) {
            exerciseAdvice.add("胸闷胸痛未明确前避免剧烈运动，出现持续不适应及时就医。");
        }

        String followUpReminder = source.isBlank()
                ? "当前暂无近期诊疗数据，建议完善病历、处方或检查检验结果后再生成个性化建议。"
                : "如症状持续、加重或出现明显不适，请按医嘱及时复诊。";
        return new HealthAdviceResponse(
                distinct(dietAdvice),
                distinct(lifestyleAdvice),
                distinct(exerciseAdvice),
                distinct(medicationNotes),
                followUpReminder,
                "基于内部服务传入的最近病历、处方和检查/检验摘要生成。",
                false,
                true,
                LocalDateTime.now()
        );
    }

    private List<String> distinct(List<String> values) {
        return values.stream().filter(value -> value != null && !value.isBlank()).distinct().limit(6).toList();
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
