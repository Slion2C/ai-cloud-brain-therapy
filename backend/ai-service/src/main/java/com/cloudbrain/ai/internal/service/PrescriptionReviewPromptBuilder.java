package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PrescriptionReviewPromptBuilder {

    private static final String DEFAULT_SYSTEM = ""
            + "你是资深临床药师，负责审核医生开具的处方。任务：根据患者过敏史、既往用药、当前诊断和药品列表，判断处方风险。\n"
            + "\n"
            + "【审核规则】\n"
            + "1. 每次回复必须是合法 JSON，不要 markdown 围栏、不要解释、不要寒暄。\n"
            + "2. riskLevel 只能取：低风险、中风险、高风险。\n"
            + "3. reviewResult 只能取：审核通过、审核通过，有注意事项、审核未通过。\n"
            + "4. 高风险场景（allowSubmit=false）：\n"
            + "   - 药品与患者过敏史直接匹配（如患者青霉素过敏但开青霉素类药物）\n"
            + "   - 药品对当前诊断为明确禁忌\n"
            + "   - 药品之间存在严重相互作用（会危及生命）\n"
            + "5. 中风险场景（allowSubmit=true 但需注意）：\n"
            + "   - 药品间有需要监测的相互作用\n"
            + "   - 剂量偏高但仍在安全范围\n"
            + "   - 患者既往病史需关注但非直接禁忌\n"
            + "6. 低风险场景（allowSubmit=true）：处方合理，无明显风险。\n"
            + "7. interactions 数组：列出每一条药物-药物相互作用，severity 取 high/mid/low，description 简明描述。\n"
            + "8. allergyRisks 数组：列出每一条药物-过敏原命中，无命中则返回空数组。\n"
            + "9. 若下方【规则库预扫命中】存在条目，必须至少覆盖其风险等级（可以更严重但不能更轻）。\n"
            + "10. 不要自行给出具体剂量数值、最大剂量或替代药物剂量；剂量判断只以规则库命中为准，没有命中时只提示“请按药品说明书核对剂量”。\n";

    private final AiPromptTemplateService promptTemplateService;

    public PrescriptionReviewPromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(InternalAiPrescriptionCheckRequest request,
                        List<InternalAiPrescriptionCheckResponse.Interaction> ruleInteractions,
                        List<InternalAiPrescriptionCheckResponse.AllergyRisk> ruleAllergyRisks) {
        StringBuilder p = new StringBuilder();
        p.append(promptTemplateService.getTemplateOrDefault("PRESCRIPTION_REVIEW", DEFAULT_SYSTEM));
        p.append("\n【患者信息】\n");
        // The name is not sent to the external model.
        p.append("- 过敏史：").append(orNone(request.allergyHistory())).append("\n");
        p.append("- 初步诊断：").append(orDash(request.diagnosis())).append("\n");

        p.append("\n【本次处方药品】\n");
        if (request.items() == null || request.items().isEmpty()) {
            p.append("（未提供药品明细）\n");
        } else {
            int idx = 1;
            for (InternalAiPrescriptionCheckRequest.Item it : request.items()) {
                p.append(idx++).append(". ").append(orDash(it.drugName()))
                        .append(" | 规格：").append(orDash(it.specification()))
                        .append(" | 剂量：").append(orDash(it.dosage()))
                        .append(" | 频次：").append(orDash(it.frequency()))
                        .append(" | 用法：").append(orDash(it.usageMethod()))
                        .append(" | 数量：").append(orDash(it.quantity()));
                if (it.notes() != null && !it.notes().isBlank()) {
                    p.append(" | 备注：").append(it.notes());
                }
                p.append("\n");
            }
        }

        p.append("\n【规则库预扫命中】（供参考，作为最低风险等级基线）\n");
        if ((ruleInteractions == null || ruleInteractions.isEmpty())
                && (ruleAllergyRisks == null || ruleAllergyRisks.isEmpty())) {
            p.append("- 无\n");
        } else {
            if (ruleInteractions != null) {
                for (InternalAiPrescriptionCheckResponse.Interaction i : ruleInteractions) {
                    p.append("- [").append(i.level()).append("] ").append(i.message()).append("\n");
                }
            }
            if (ruleAllergyRisks != null) {
                for (InternalAiPrescriptionCheckResponse.AllergyRisk a : ruleAllergyRisks) {
                    p.append("- [过敏] 药品 ").append(a.drugName())
                            .append(" 与过敏原 ").append(a.allergen())
                            .append("：").append(a.description()).append("\n");
                }
            }
        }

        p.append("\n【JSON 输出格式】\n");
        p.append("{\"riskLevel\":\"低风险|中风险|高风险\",");
        p.append("\"reviewResult\":\"审核通过|审核通过，有注意事项|审核未通过\",");
        p.append("\"reviewSuggestion\":\"面向医生的一段中文建议\",");
        p.append("\"interactions\":[{\"severity\":\"high|mid|low\",\"description\":\"...\"}],");
        p.append("\"allergyRisks\":[{\"drugName\":\"...\",\"allergen\":\"...\",\"description\":\"...\"}],");
        p.append("\"allowSubmit\":true|false}\n");
        p.append("\n仅输出 JSON，以 { 开头。\n");
        return PromptRedactor.redact(p.toString(), request.patientName() == null ? List.of() : List.of(request.patientName()));
    }

    private String orDash(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private String orNone(String s) {
        return s == null || s.isBlank() ? "无" : s;
    }
}
