package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordRequest;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MedicalRecordPromptBuilder {

    private static final String DEFAULT_SYSTEM = ""
            + "你是资深门诊医生助手，任务：把医生录入的问诊上下文整理为结构化电子病历草稿，供医生二次编辑与确认。\n"
            + "\n"
            + "【严格规则】\n"
            + "1. 每次回复必须是合法 JSON，不要 markdown 围栏、不要解释、不要寒暄。\n"
            + "2. 六个字段必须全部输出：chiefComplaint / presentIllness / pastHistory / physicalExam / diagnosis / treatmentAdvice。\n"
            + "3. 严格基于医生给出的问诊上下文，不要凭空编造未经描述的症状、体征或既往病史。\n"
            + "4. 若某字段医生未明确提供，请根据主诉合理概括（如现病史）或如实写\"暂未记录\"，但不要写\"AI 无法确定\"这类字样。\n"
            + "5. treatmentAdvice 使用编号列表（例如 1. xxx  2. xxx），列出诊断相关的检查、用药方向、随访建议。\n"
            + "6. 输出结果作为草稿，末尾提醒医生复核。\n"
            + "7. 若提供了【问诊逐句转写】，请先判断每句话是医生说的还是患者说的（根据术语/句式/内容语气），\n"
            + "   然后：\n"
            + "   - 患者的话（症状描述、时间、病史陈述）→ chiefComplaint / presentIllness / pastHistory\n"
            + "   - 医生的话（口述查体、诊断结论、用药建议）→ physicalExam / diagnosis / treatmentAdvice\n"
            + "   转写为唯一权威事实源，不要与转写内容矛盾。\n";

    private final AiPromptTemplateService promptTemplateService;

    public MedicalRecordPromptBuilder(AiPromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    public String build(InternalAiMedicalRecordRequest request) {
        StringBuilder p = new StringBuilder();
        p.append(promptTemplateService.getTemplateOrDefault("MEDICAL_RECORD", DEFAULT_SYSTEM));

        p.append("\n【患者信息】\n");
        // The name is not sent to the external model; age and gender are enough for the draft.
        p.append("- 年龄：").append(request.age() == null ? "-" : request.age()).append("\n");
        p.append("- 性别：").append(orDash(request.gender())).append("\n");

        p.append("\n【本次问诊上下文】\n");
        p.append("- 主诉：").append(orDash(request.chiefComplaint())).append("\n");
        p.append("- 现病史（医生录入）：").append(orNone(request.presentIllness())).append("\n");
        p.append("- 既往史：").append(orNone(request.pastHistory())).append("\n");
        p.append("- 体格检查：").append(orNone(request.physicalExam())).append("\n");
        p.append("- 初步诊断：").append(orDash(request.initialDiagnosis())).append("\n");
        if (request.note() != null && !request.note().isBlank()) {
            p.append("- 医生备注：").append(request.note()).append("\n");
        }

        if (request.transcriptSegments() != null && !request.transcriptSegments().isBlank()) {
            p.append("\n【问诊逐句转写】（时间戳无说话人标签，需你自行判断说话人）\n");
            p.append(request.transcriptSegments()).append("\n");
            p.append("以上转写内容为原始记录，请以此为准提炼结构化病历。\n");
        }

        if (request.triageSummary() != null && !request.triageSummary().isBlank()) {
            p.append("\n【AI 分诊摘要】\n").append(request.triageSummary()).append("\n");
        }
        if (request.historicalRecordSummary() != null && !request.historicalRecordSummary().isBlank()) {
            p.append("\n【最近历史病历摘要】\n").append(request.historicalRecordSummary()).append("\n");
        }
        if (request.clinicalResultSummary() != null && !request.clinicalResultSummary().isBlank()) {
            p.append("\n【最近检查/检验摘要】\n").append(request.clinicalResultSummary()).append("\n");
        }

        p.append("\n【JSON 输出格式】\n");
        p.append("{\"chiefComplaint\":\"…\",\"presentIllness\":\"…\",\"pastHistory\":\"…\",");
        p.append("\"physicalExam\":\"…\",\"diagnosis\":\"…\",\"treatmentAdvice\":\"1. … 2. … 3. …\"}\n");
        p.append("\n仅输出 JSON，以 { 开头。\n");
        return PromptRedactor.redact(p.toString(), request.patientName() == null ? List.of() : List.of(request.patientName()));
    }

    private String orDash(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private String orNone(String s) {
        return s == null || s.isBlank() ? "暂未记录" : s;
    }
}
