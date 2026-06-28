package com.cloudbrain.clinicalai.service;

import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import org.springframework.stereotype.Component;

@Component
public class ClinicalResultPromptBuilder {

    private static final String DEFAULT_TEMPLATE = "你是医院临床辅助解读助手。请基于检查或检验结果，为医生和患者生成简明、谨慎的 AI 辅助解释。";

    private final AiPromptTemplateService promptTemplateService;

    public ClinicalResultPromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(ClinicalResultContext context) {
        return """
                %s
                注意：不能替代医生诊断，不能直接给出确定性诊断，只能说明可能含义、观察重点和复诊建议。
                请只返回 JSON：
                {
                  "aiInterpretation": "一段 80-180 字的中文辅助解释"
                }

                结果类型：%s
                患者：%s，%s，%s
                过敏史：%s
                既往史：%s
                当前用药：%s
                项目：%s
                项目类别：%s
                临床诊断：%s
                申请目的：%s
                结果摘要：%s
                异常指标：%s
                医生解读：%s
                """.formatted(
                promptTemplateService.getTemplateOrDefault("CLINICAL_RESULT_INTERPRETATION", DEFAULT_TEMPLATE),
                value(context.resultType()),
                value(context.patientName()),
                context.age() == null ? "年龄未记录" : context.age() + "岁",
                value(context.gender()),
                value(context.allergyHistory()),
                value(context.pastHistory()),
                value(context.currentMedication()),
                value(context.itemName()),
                value(context.itemCategory()),
                value(context.clinicalDiagnosis()),
                value(context.purpose()),
                value(context.resultSummary()),
                value(context.abnormalFlags()),
                value(context.doctorInterpretation())
        );
    }

    private String value(String value) {
        return value == null || value.isBlank() ? "未记录" : value.trim();
    }
}
