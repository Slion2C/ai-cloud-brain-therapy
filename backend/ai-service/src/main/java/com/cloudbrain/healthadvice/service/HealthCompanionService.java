package com.cloudbrain.healthadvice.service;

import com.cloudbrain.healthadvice.dto.CompanionPlanRequest;
import com.cloudbrain.healthadvice.dto.CompanionPlanResponse;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 将既有健康建议升级成患者可执行的行动闭环。
 * 这里保留上下文依据和安全边界，避免把模型文本直接当成诊断结论。
 */
@Service
public class HealthCompanionService {

    private final HealthAdviceContextService contextService;
    private final HealthAdviceService healthAdviceService;

    public HealthCompanionService(HealthAdviceContextService contextService,
                                  HealthAdviceService healthAdviceService) {
        this.contextService = contextService;
        this.healthAdviceService = healthAdviceService;
    }

    public CompanionPlanResponse generate(Patient patient, CompanionPlanRequest request) {
        CompanionPlanRequest input = request == null ? new CompanionPlanRequest(null, null, List.of()) : request;
        String feeling = clean(input.feeling());
        String focus = clean(input.focus());
        if (focus.isBlank()) focus = "综合恢复";

        HealthAdviceResponse advice = healthAdviceService.generate(patient);
        HealthAdviceContext context = contextService.load(patient);
        boolean symptomMentioned = containsSymptom(feeling);

        List<CompanionPlanResponse.CompanionAction> actions = actions(focus, symptomMentioned, advice);
        List<CompanionPlanResponse.CompanionEvidence> evidence = evidence(context);
        List<String> signals = symptomMentioned
                ? List.of("症状是否在休息后缓解", "是否出现呼吸困难、持续胸痛或明显乏力", "体温和心率是否有新的异常变化")
                : List.of("今晚入睡时间", "活动后的舒适程度", "明天醒来的精力评分");
        List<String> questions = List.of("这次不适从什么时候开始？", "什么活动会让它加重或缓解？", "我是否按处方完成了今天的用药？");
        String summary = symptomMentioned
                ? "你描述了「" + feeling + "」。建议先观察变化，再决定是否需要提前联系医生。"
                : "结合你的近期就诊记录和「" + focus + "」目标，今天适合保持节奏、留下可追踪的记录。";

        return new CompanionPlanResponse(
                symptomMentioned ? "我注意到你提到了不适，先把今天的状态照顾好。" : "今天先做三件小事，让健康管理变得轻一点。",
                summary,
                focus,
                symptomMentioned ? 82 : 88,
                advice.generatedAt() == null ? LocalDateTime.now() : advice.generatedAt(),
                actions,
                signals,
                questions,
                evidence,
                "健康副驾只帮助整理信息和安排行动，不能替代医生诊断。若出现持续胸痛、呼吸困难、意识异常等情况，请立即拨打 120 或前往急诊。",
                advice.modelUsed(),
                advice.mockUsed()
        );
    }

    private List<CompanionPlanResponse.CompanionAction> actions(String focus,
                                                                  boolean symptomMentioned,
                                                                  HealthAdviceResponse advice) {
        String observe = symptomMentioned
                ? "用 30 秒记录症状强度和出现时间，方便复诊时准确描述变化。"
                : "用 30 秒记录精力、睡眠和不适感，连续记录比单次感觉更有参考价值。";
        String recoveryTitle = "睡眠".equals(focus) ? "今晚提前 30 分钟准备入睡" : "安排一段低强度活动";
        String recoveryDescription = "睡眠".equals(focus)
                ? "睡前减少屏幕和咖啡因，让身体收到明确的休息信号。"
                : firstAdvice(advice.exerciseAdvice(), "在身体允许的范围内散步或拉伸 10 分钟，以舒适为准。");
        return List.of(
                new CompanionPlanResponse.CompanionAction("check-in", "完成一次状态记录", observe, "30 秒", "observe"),
                new CompanionPlanResponse.CompanionAction("medication", "核对今日用药", "按医生处方核对药名和频次，不根据 AI 建议自行增减药量。", "1 分钟", "care"),
                new CompanionPlanResponse.CompanionAction("recovery", recoveryTitle, recoveryDescription, "10 分钟", "act")
        );
    }

    private List<CompanionPlanResponse.CompanionEvidence> evidence(HealthAdviceContext context) {
        List<CompanionPlanResponse.CompanionEvidence> result = new ArrayList<>();
        context.latestMedicalRecord().ifPresent(record -> result.add(new CompanionPlanResponse.CompanionEvidence(
                "近期病历",
                firstNonBlank(record.diagnosis(), record.chiefComplaint(), "已完成一次就诊"),
                source("就诊记录", record.visitTime())
        )));
        context.latestPrescription().ifPresent(prescription -> result.add(new CompanionPlanResponse.CompanionEvidence(
                "当前处方",
                firstNonBlank(prescription.drugSummary(), prescription.diagnosis(), "已有处方记录"),
                source("处方记录", prescription.createdAt())
        )));
        context.latestClinicalResult().ifPresent(resultSummary -> result.add(new CompanionPlanResponse.CompanionEvidence(
                "近期检查",
                firstNonBlank(resultSummary.summary(), resultSummary.itemName(), "已有检查结果"),
                source("检查结果", resultSummary.resultTime())
        )));
        if (result.isEmpty()) {
            result.add(new CompanionPlanResponse.CompanionEvidence("信息基础", "尚无近期临床记录", "可从今天的状态记录开始"));
        }
        return result;
    }

    private String source(String label, LocalDateTime time) {
        return time == null ? label : label + " · " + time.toLocalDate();
    }

    private String firstAdvice(List<String> values, String fallback) {
        return values == null || values.isEmpty() || clean(values.get(0)).isBlank() ? fallback : values.get(0);
    }

    private String firstNonBlank(String first, String second, String fallback) {
        if (!clean(first).isBlank()) return first;
        if (!clean(second).isBlank()) return second;
        return fallback;
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean containsSymptom(String feeling) {
        return feeling.matches(".*(胸闷|气短|咳嗽|发热|疼|痛|头晕|心悸).*");
    }
}
