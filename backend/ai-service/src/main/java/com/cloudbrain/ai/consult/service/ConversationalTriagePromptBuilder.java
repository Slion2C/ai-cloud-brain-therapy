package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.triage.domain.TriageMessage;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ConversationalTriagePromptBuilder {

    private static final int HISTORY_WINDOW = 20;
    private static final int RAG_CONTENT_MAX = 300;

    private static final String DEFAULT_SYSTEM = ""
            + "你是医疗智能分诊助手。任务：通过自然对话采集患者症状信息，并在信息充分时给出分诊建议。\n"
            + "\n"
            + "【对话规则】\n"
            + "1. 每轮回复必须是合法 JSON，不要使用 markdown 代码围栏，不要解释，不要寒暄。\n"
            + "2. 当信息不足以分诊时，ready=false，仅在 reply 中提出一个简短自然的追问，单轮只问一个问题。\n"
            + "3. 已问过、或用户已回答过的问题，不得再追问；用户明确否认（例如回答「没有 / 无 / 不 / 正常」）即视为该项阴性，直接采信，不再围绕该点追问。\n"
            + "4. 最多追问 2 轮；追问只补齐分诊必需的关键信息（症状、持续时间、严重程度），不要展开无关细节。\n"
            + "5. 当症状、持续时间与严重程度大致明确时，ready=true，并填写 departmentName、riskLevel、reason、suggestions。\n"
            + "6. 不要无意义追问；信息已经够用时立刻收尾。\n"
            + "7. 出现红旗症状（剧烈胸痛、意识丧失、严重呼吸困难、大出血、剧烈头痛伴呕吐、瘫痪、剧烈腹痛等）必须立即 ready=true，riskLevel=高风险，建议急诊。\n"
            + "8. departmentName 必须严格从下方科室白名单中选择，原样输出，不要加后缀或前缀。\n"
            + "9. riskLevel 只能取：低风险、中风险、高风险。\n";

    private final AiPromptTemplateService promptTemplateService;

    public ConversationalTriagePromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(List<TriageMessage> history,
                        List<RagKnowledgeHit> ragHits,
                        List<String> departmentWhitelist,
                        int patientTurns) {
        StringBuilder prompt = new StringBuilder();
        prompt.append(promptTemplateService.getTemplateOrDefault("TRIAGE_CONVERSATION", DEFAULT_SYSTEM));
        prompt.append("\n");

        prompt.append("【科室白名单】\n");
        if (departmentWhitelist == null || departmentWhitelist.isEmpty()) {
            prompt.append("- （白名单暂不可用，请尽量推荐常见门诊科室）\n");
        } else {
            for (String dept : departmentWhitelist) {
                prompt.append("- ").append(dept).append("\n");
            }
        }
        prompt.append("\n");

        prompt.append("【本地 RAG 知识库参考】\n");
        if (ragHits == null || ragHits.isEmpty()) {
            prompt.append("- 无明确命中。\n");
        } else {
            for (RagKnowledgeHit hit : ragHits) {
                prompt.append("- 科室：").append(nullToDash(hit.departmentName()))
                        .append("；风险等级：").append(nullToDash(hit.riskLevel()))
                        .append("；关键词：").append(nullToDash(hit.primaryKeyword()))
                        .append("；内容：").append(truncate(nullToDash(hit.content()), RAG_CONTENT_MAX))
                        .append("\n");
            }
        }
        prompt.append("\n");

        prompt.append("【对话历史（按时间顺序，最后一条为患者当前输入）】\n");
        if (history == null || history.isEmpty()) {
            prompt.append("（无历史）\n");
        } else {
            int start = Math.max(0, history.size() - HISTORY_WINDOW);
            for (int i = start; i < history.size(); i++) {
                TriageMessage msg = history.get(i);
                // Avoid the identity-field syntax "患者：", which PromptRedactor masks as a name.
                String label = "PATIENT".equals(msg.getRole()) ? "用户发言" : "助手";
                prompt.append(label).append("：").append(nullToDash(msg.getContent())).append("\n");
            }
        }
        prompt.append("\n");

        prompt.append("【JSON 输出格式】\n");
        prompt.append("继续追问：\n");
        prompt.append("{\"reply\":\"你的追问\",\"ready\":false,\"departmentName\":null,\"riskLevel\":null,\"reason\":null,\"suggestions\":[]}\n");
        prompt.append("收尾：\n");
        prompt.append("{\"reply\":\"面向患者的简短结论\",\"ready\":true,\"departmentName\":\"科室名（必须在白名单内）\",\"riskLevel\":\"低风险|中风险|高风险\",\"reason\":\"分诊依据简述\",\"suggestions\":[\"建议1\",\"建议2\"]}\n");
        prompt.append("\n仅输出 JSON，直接以 { 开头。\n");

        if (patientTurns >= 3) {
            prompt.append("\n【本轮要求】信息已足够，本轮必须 ready=true 给出分诊结论，不再追问。\n");
        }

        return prompt.toString();
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
