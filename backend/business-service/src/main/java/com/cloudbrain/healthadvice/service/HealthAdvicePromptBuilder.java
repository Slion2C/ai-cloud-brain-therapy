package com.cloudbrain.healthadvice.service;

import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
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
        context.latestExamResult().ifPresentOrElse(
                exam -> appendExamResult(prompt, exam),
                () -> prompt.append("最近检查结果：暂无\n")
        );
        return prompt.toString();
    }

    private void appendMedicalRecord(StringBuilder prompt, MedicalRecord record) {
        prompt.append("最近病历：\n")
                .append("- 主诉：").append(blank(record.getChiefComplaint())).append('\n')
                .append("- 现病史：").append(blank(record.getPresentIllness())).append('\n')
                .append("- 诊断：").append(blank(record.getDiagnosis())).append('\n')
                .append("- 治疗意见：").append(blank(record.getTreatmentAdvice())).append('\n');
    }

    private void appendPrescription(StringBuilder prompt, Prescription prescription) {
        prompt.append("最近处方：\n")
                .append("- 诊断：").append(blank(prescription.getDiagnosis())).append('\n')
                .append("- 审核结果：").append(blank(prescription.getReviewResult())).append('\n')
                .append("- 审核建议：").append(blank(prescription.getReviewSuggestion())).append('\n')
                .append("- 药品：");
        String drugs = prescription.getItems().stream()
                .map(PrescriptionItem::getDrugName)
                .filter(name -> name != null && !name.isBlank())
                .reduce((left, right) -> left + "、" + right)
                .orElse("暂无");
        prompt.append(drugs).append('\n');
    }

    private void appendExamResult(StringBuilder prompt, ExamResult exam) {
        prompt.append("最近检查结果：\n")
                .append("- 检查项目：").append(blank(exam.getExamItem())).append('\n')
                .append("- 结果摘要：").append(blank(exam.getSummary())).append('\n')
                .append("- 异常指标：").append(blank(exam.getAbnormalFlags())).append('\n')
                .append("- 医生解读：").append(blank(exam.getDoctorInterpretation())).append('\n')
                .append("- AI 解释：").append(blank(exam.getAiInterpretation())).append('\n');
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? "暂无" : value;
    }
}
