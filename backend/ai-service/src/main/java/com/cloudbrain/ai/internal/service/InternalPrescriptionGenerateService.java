package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionGenerateRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionGenerateResponse;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionGenerateResponse.Item;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class InternalPrescriptionGenerateService {

    private static final Logger log = LoggerFactory.getLogger(InternalPrescriptionGenerateService.class);

    private static final String DEFAULT_SYSTEM = ""
            + "你是资深门诊医生助手，任务：根据患者症状、现病史、既往史、过敏史、当前用药和初步诊断，从下方【可用药品白名单】中挑选合适的药品，生成一份处方草稿。\n"
            + "\n"
            + "【严格规则】\n"
            + "1. 每次回复必须是合法 JSON，不要 markdown 围栏、不要解释、不要寒暄。\n"
            + "2. 只能从【可用药品白名单】中挑药，drugName 和 specification 必须与白名单完全一致。禁止编造白名单外的药品。\n"
            + "3. 严格遵守患者过敏史，禁止推荐会引发过敏的药品或其同类药。\n"
            + "4. 剂量、频次、用法、数量应符合成人常规临床用量，并考虑年龄和性别。\n"
            + "5. 每一条 reason 简短说明为何选此药（对应症状或诊断）。\n"
            + "6. items 通常 1-5 项。若诊断不明或白名单里没合适药，返回空数组并在 reasoning 说明原因。\n"
            + "7. 输出为处方【草稿】，需要医生确认，reasoning 中提醒医生复核。\n";

    private final LlmClientService llmClientService;
    private final AiPromptTemplateService promptTemplateService;
    private final AiCallLogService aiCallLogService;
    private final ObjectMapper objectMapper;

    public InternalPrescriptionGenerateService(LlmClientService llmClientService,
                                               AiPromptTemplateService promptTemplateService,
                                               AiCallLogService aiCallLogService,
                                               ObjectMapper objectMapper) {
        this.llmClientService = llmClientService;
        this.promptTemplateService = promptTemplateService;
        this.aiCallLogService = aiCallLogService;
        this.objectMapper = objectMapper;
    }

    public InternalAiPrescriptionGenerateResponse generate(InternalAiPrescriptionGenerateRequest request) {
        long startedAt = System.currentTimeMillis();
        List<InternalAiPrescriptionGenerateRequest.AvailableDrug> inventory =
                request.inventory() == null ? List.of() : request.inventory();

        if (inventory.isEmpty()) {
            String msg = "药品库存为空，暂无法生成 AI 处方，请联系管理员维护库存后重试。";
            aiCallLogService.log("PRESCRIPTION_GENERATE", null, false, true, false,
                    summaryReq(request, inventory), "empty inventory", null,
                    System.currentTimeMillis() - startedAt);
            return new InternalAiPrescriptionGenerateResponse(List.of(), msg, false, true);
        }

        String prompt = buildPrompt(request, inventory);
        LlmCallResult callResult = llmClientService.chat(prompt);
        if (!callResult.success()) {
            aiCallLogService.log("PRESCRIPTION_GENERATE", callResult.model(), false, true, false,
                    summaryReq(request, inventory), null, callResult.errorMessage(),
                    System.currentTimeMillis() - startedAt);
            return new InternalAiPrescriptionGenerateResponse(
                    List.of(),
                    "AI 模型暂不可用，请手动开方。",
                    false, true);
        }

        try {
            String json = extractJson(callResult.content());
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {});
            List<Item> filtered = parseItems(data.get("items"), inventory);
            String reasoning = str(data.get("reasoning"));
            if (reasoning.isBlank()) {
                reasoning = filtered.isEmpty()
                        ? "AI 未从当前库存中选出合适药品，建议医生根据诊断手动开方。"
                        : "以上为 AI 根据当前症状与库存生成的处方草稿，请医生核对后确认。";
            }
            aiCallLogService.log("PRESCRIPTION_GENERATE", callResult.model(), true, false, false,
                    summaryReq(request, inventory),
                    "生成 " + filtered.size() + " 条药品",
                    null,
                    System.currentTimeMillis() - startedAt);
            return new InternalAiPrescriptionGenerateResponse(filtered, reasoning, true, false);
        } catch (Exception ex) {
            log.warn("[PrescriptionGenerate] parse failed: {}", ex.getMessage());
            aiCallLogService.log("PRESCRIPTION_GENERATE", callResult.model(), true, true, false,
                    summaryReq(request, inventory), null,
                    "解析失败：" + ex.getMessage(),
                    System.currentTimeMillis() - startedAt);
            return new InternalAiPrescriptionGenerateResponse(
                    List.of(),
                    "AI 响应解析失败，请重试或手动开方。",
                    false, true);
        }
    }

    private String buildPrompt(InternalAiPrescriptionGenerateRequest request,
                               List<InternalAiPrescriptionGenerateRequest.AvailableDrug> inventory) {
        StringBuilder p = new StringBuilder();
        p.append(promptTemplateService.getTemplateOrDefault("PRESCRIPTION_GENERATE", DEFAULT_SYSTEM));
        p.append("\n【患者信息】\n");
        // The name is not sent to the external model.
        p.append("- 年龄：").append(request.age() == null ? "-" : request.age()).append("\n");
        p.append("- 性别：").append(dash(request.gender())).append("\n");
        p.append("- 主诉：").append(dash(request.chiefComplaint())).append("\n");
        p.append("- 现病史：").append(dash(request.presentIllness())).append("\n");
        p.append("- 既往史：").append(none(request.pastHistory())).append("\n");
        p.append("- 过敏史：").append(none(request.allergyHistory())).append("\n");
        p.append("- 当前用药：").append(none(request.currentMedication())).append("\n");
        p.append("- 初步诊断：").append(dash(request.initialDiagnosis())).append("\n");

        p.append("\n【可用药品白名单】（drugName | specification | 库存）\n");
        for (InternalAiPrescriptionGenerateRequest.AvailableDrug d : inventory) {
            p.append("- ").append(d.drugName())
                    .append(" | ").append(d.specification() == null ? "-" : d.specification())
                    .append(" | ").append(d.stockQuantity() == null ? 0 : d.stockQuantity())
                    .append("\n");
        }

        p.append("\n【JSON 输出格式】\n");
        p.append("{\"items\":[{\"drugName\":\"（白名单原文）\",\"specification\":\"（白名单原文）\",");
        p.append("\"dosage\":\"...\",\"frequency\":\"...\",\"usageMethod\":\"...\",\"quantity\":\"...\",\"reason\":\"...\"}],");
        p.append("\"reasoning\":\"整体思路的一段中文说明\"}\n");
        p.append("\n仅输出 JSON，以 { 开头。\n");
        return PromptRedactor.redact(p.toString(), request.patientName() == null ? List.of() : List.of(request.patientName()));
    }

    private List<Item> parseItems(Object value,
                                  List<InternalAiPrescriptionGenerateRequest.AvailableDrug> inventory) {
        List<Item> out = new ArrayList<>();
        if (!(value instanceof List<?> list)) return out;
        Set<String> whitelist = new HashSet<>();
        for (InternalAiPrescriptionGenerateRequest.AvailableDrug d : inventory) {
            whitelist.add(key(d.drugName(), d.specification()));
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) continue;
            String drugName = str(map.get("drugName"));
            String spec = str(map.get("specification"));
            if (drugName.isBlank()) continue;
            if (!whitelist.contains(key(drugName, spec))) {
                log.debug("[PrescriptionGenerate] LLM returned drug not in whitelist: {} {}", drugName, spec);
                continue;
            }
            out.add(new Item(
                    drugName, spec,
                    str(map.get("dosage")),
                    str(map.get("frequency")),
                    str(map.get("usageMethod")),
                    str(map.get("quantity")),
                    str(map.get("reason"))
            ));
        }
        return out;
    }

    private String key(String drugName, String spec) {
        return (drugName == null ? "" : drugName.trim().toLowerCase(Locale.ROOT))
                + "|" + (spec == null ? "" : spec.trim().toLowerCase(Locale.ROOT));
    }

    private String extractJson(String raw) {
        if (raw == null) return "";
        String text = raw.trim();
        int fenceStart = text.indexOf("```");
        if (fenceStart >= 0) {
            int contentStart = text.indexOf('\n', fenceStart);
            int fenceEnd = text.indexOf("```", contentStart + 1);
            if (contentStart >= 0 && fenceEnd > contentStart) {
                return text.substring(contentStart + 1, fenceEnd).trim();
            }
        }
        int s = text.indexOf('{');
        int e = text.lastIndexOf('}');
        return (s >= 0 && e > s) ? text.substring(s, e + 1) : text;
    }

    private String str(Object v) {
        return v == null ? "" : v.toString().trim();
    }

    private String dash(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private String none(String s) {
        return s == null || s.isBlank() ? "无" : s;
    }

    private String summaryReq(InternalAiPrescriptionGenerateRequest request,
                              List<InternalAiPrescriptionGenerateRequest.AvailableDrug> inventory) {
        return "诊断：" + dash(request.initialDiagnosis())
                + "；症状：" + dash(request.chiefComplaint())
                + "；库存药品：" + inventory.size();
    }
}
