package com.cloudbrain.healthadvice.service;

import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import org.springframework.stereotype.Component;

@Component
public class HealthAdvicePromptBuilder {

    private static final String SCENE = "HEALTH_ADVICE";

    private static final String DEFAULT_TEMPLATE = """
            你是医疗健康管理助手，请根据患者最近一次诊疗资料生成生活方式与饮食建议。
            建议仅用于健康管理参考，不能替代医生诊断或治疗方案。
            请只返回 JSON，不要返回 Markdown 或额外说明。JSON 字段必须为：
            dietAdvice、lifestyleAdvice、exerciseAdvice、medicationNotes、followUpReminder、basisSummary。
            其中前四个字段是字符串数组，followUpReminder 和 basisSummary 是字符串。
            """;

    private final AiPromptTemplateService promptTemplateService;

    public HealthAdvicePromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(HealthAdviceContext context) {
        return build(context, "");
    }

    /** ruleText: matched rule-library entries; the model should stay within them and say so in basisSummary. */
    public String build(HealthAdviceContext context, String ruleText) {
        String template = promptTemplateService.getTemplateOrDefault(SCENE, DEFAULT_TEMPLATE);
        StringBuilder prompt = new StringBuilder(template.trim()).append("\n\n");

        context.latestMedicalRecord().ifPresentOrElse(
                record -> appendMedicalRecord(prompt, record),
                () -> prompt.append("最近病历：暂无\n")
        );
        context.latestPrescription().ifPresentOrElse(
                prescription -> appendPrescription(prompt, prescription),
                () -> prompt.append("最近处方：暂无\n")
        );
        context.latestClinicalResult().ifPresentOrElse(
                result -> appendClinicalResult(prompt, result),
                () -> prompt.append("最近检查/检验结果：暂无\n")
        );

        prompt.append("\n【本地规则库参考（未经医学审核，仅作参考）】\n")
                .append(ruleText == null || ruleText.isBlank() ? "未命中规则库条目。\n" : ruleText)
                .append("建议应与上述规则一致；规则未覆盖的内容只给通用、保守的建议，不给剂量和具体药物。\n");

        prompt.append("\n【JSON 输出格式】\n");
        prompt.append("{\"dietAdvice\":[\"...\"],\"lifestyleAdvice\":[\"...\"],");
        prompt.append("\"exerciseAdvice\":[\"...\"],\"medicationNotes\":[\"...\"],");
        prompt.append("\"followUpReminder\":\"...\",\"basisSummary\":\"...\"}\n");
        prompt.append("\n严格要求：仅输出上述 JSON，第一个字符必须是 {，不要 markdown 围栏、不要任何解释文字。\n");
        return prompt.toString();
    }

    private void appendMedicalRecord(StringBuilder prompt, OutpatientInternalClient.MedicalRecordSummary record) {
        prompt.append("最近病历：\n")
                .append("- 主诉：").append(blank(record.chiefComplaint())).append('\n')
                .append("- 诊断：").append(blank(record.diagnosis())).append('\n')
                .append("- 治疗意见：").append(blank(record.treatmentAdvice())).append('\n');
    }

    private void appendPrescription(StringBuilder prompt, PrescriptionInternalClient.PrescriptionSummary prescription) {
        prompt.append("最近处方：\n")
                .append("- 处方号：").append(blank(prescription.prescriptionNo())).append('\n')
                .append("- 诊断：").append(blank(prescription.diagnosis())).append('\n')
                .append("- 状态：").append(blank(prescription.status())).append('\n')
                .append("- 审核风险：").append(blank(prescription.reviewRiskLevel())).append('\n');
    }

    private void appendClinicalResult(StringBuilder prompt, InspectionInternalClient.ClinicalResultSummary result) {
        prompt.append("最近检查/检验结果：\n")
                .append("- 类型：").append(blank(result.resultType())).append('\n')
                .append("- 项目：").append(blank(result.itemName())).append('\n')
                .append("- 结果摘要：").append(blank(result.summary())).append('\n')
                .append("- 异常指标：").append(blank(result.abnormalFlags())).append('\n')
                .append("- 医生解读：").append(blank(result.doctorInterpretation())).append('\n')
                .append("- AI 辅助解释：").append(blank(result.aiInterpretation())).append('\n');
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? "暂无" : value;
    }
}
