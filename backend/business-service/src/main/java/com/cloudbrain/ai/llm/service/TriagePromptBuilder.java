package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import org.springframework.stereotype.Service;

@Service
public class TriagePromptBuilder {

    private static final String DEFAULT_TEMPLATE = "你是医疗智能分诊助手。请根据患者信息、症状描述和本地知识库命中内容，给出辅助分诊建议。";

    private final AiPromptTemplateService promptTemplateService;

    public TriagePromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(TriageAiRequest request) {
        StringBuilder prompt = new StringBuilder();
        prompt.append(promptTemplateService.getTemplateOrDefault("TRIAGE", DEFAULT_TEMPLATE)).append("\n");
        prompt.append("重要限制：你的回答不能替代医生诊断；如存在高风险症状，应提示及时线下就医或急诊。\n\n");
        prompt.append("【患者信息】\n");
        prompt.append("- 年龄：").append(value(request.age())).append("\n");
        prompt.append("- 性别：").append(value(request.gender())).append("\n");
        prompt.append("- 既往史：").append(value(request.pastHistory())).append("\n");
        prompt.append("- 过敏史：").append(value(request.allergyHistory())).append("\n");
        prompt.append("- 当前用药：").append(value(request.currentMedication())).append("\n\n");
        prompt.append("【症状信息】\n");
        prompt.append("- 症状描述：").append(value(request.symptomDescription())).append("\n");
        prompt.append("- 持续时间：").append(value(request.duration())).append("\n");
        prompt.append("- 是否发热：").append(Boolean.TRUE.equals(request.fever()) ? "是" : "否").append("\n");
        prompt.append("- 疼痛等级：").append(value(request.painLevel())).append("，0 表示无痛，10 表示最严重疼痛\n\n");
        prompt.append("【本地 RAG 知识库命中】\n");
        if (request.ragHits().isEmpty()) {
            prompt.append("- 无明确命中，请谨慎推荐全科医学科或建议线下就医。\n");
        } else {
            for (RagKnowledgeHit hit : request.ragHits()) {
                prompt.append("- 科室：").append(value(hit.departmentName()))
                        .append("；风险等级：").append(value(hit.riskLevel()))
                        .append("；关键词：").append(value(hit.primaryKeyword()))
                        .append("；知识内容：").append(value(hit.content()))
                        .append("\n");
            }
        }
        prompt.append("\n请只返回 JSON，不要返回 Markdown，不要返回额外解释。JSON 格式如下：\n");
        prompt.append("{\n");
        prompt.append("  \"departmentName\": \"心内科\",\n");
        prompt.append("  \"riskLevel\": \"中风险\",\n");
        prompt.append("  \"reason\": \"推荐原因\",\n");
        prompt.append("  \"suggestions\": [\"注意事项1\", \"注意事项2\"]\n");
        prompt.append("}\n");
        return prompt.toString();
    }

    private String value(Object value) {
        return value == null || value.toString().isBlank() ? "未提供" : value.toString();
    }
}
