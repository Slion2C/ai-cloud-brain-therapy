package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiSpeakerAttributeRequest;
import com.cloudbrain.ai.internal.dto.InternalAiSpeakerAttributeResponse;
import com.cloudbrain.ai.internal.dto.InternalAiSpeakerAttributeResponse.Attribution;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SpeakerAttributionService {

    private static final Logger log = LoggerFactory.getLogger(SpeakerAttributionService.class);
    private static final Pattern JSON_ARRAY = Pattern.compile("\\[[\\s\\S]*]");

    private static final String SYSTEM_PROMPT = ""
            + "你是医疗对话说话人识别器。给定门诊问诊的分段转写，判断每段是「医生」还是「患者」说的。\n"
            + "\n"
            + "【判断依据】\n"
            + "- 医生：提问句、询问病史、口述查体所见、给出诊断建议、使用医学术语（如“查体”、“CT”、“开药”、“建议”）\n"
            + "- 患者：陈述句、描述症状/时间/感受、使用生活化词汇（如“肚子疼”、“隐隐作痛”、“昨晚开始”）\n"
            + "- 上下文：医生问完通常患者答，问答成对出现\n"
            + "\n"
            + "【输出严格要求】\n"
            + "1. 只输出 JSON 数组，不要 markdown 围栏、不要解释、不要寒暄\n"
            + "2. 数组元素必须与输入段落数一致，按 seq 顺序对应\n"
            + "3. speaker 只能是 \"doctor\" 或 \"patient\"\n"
            + "4. confidence 是 0-1 的浮点数，反映判断把握度\n"
            + "\n"
            + "【JSON 格式】\n"
            + "[{\"seq\":1,\"speaker\":\"patient\",\"confidence\":0.92},...]\n";

    private final LlmClientService llmClientService;
    private final AiCallLogService aiCallLogService;
    private final ObjectMapper objectMapper;

    public SpeakerAttributionService(LlmClientService llmClientService,
                                     AiCallLogService aiCallLogService,
                                     ObjectMapper objectMapper) {
        this.llmClientService = llmClientService;
        this.aiCallLogService = aiCallLogService;
        this.objectMapper = objectMapper;
    }

    public InternalAiSpeakerAttributeResponse attribute(InternalAiSpeakerAttributeRequest request) {
        long startedAt = System.currentTimeMillis();
        List<InternalAiSpeakerAttributeRequest.Segment> segments =
                request.segments() == null ? List.of() : request.segments();
        if (segments.isEmpty()) {
            return new InternalAiSpeakerAttributeResponse(List.of(), false, false);
        }

        String prompt = buildPrompt(segments);
        LlmCallResult callResult = llmClientService.chat(prompt);

        if (callResult != null && callResult.success() && callResult.content() != null) {
            List<Attribution> parsed = parseAttributions(callResult.content(), segments);
            if (!parsed.isEmpty()) {
                aiCallLogService.log(
                        "SPEAKER_ATTRIBUTION",
                        callResult.model(),
                        true,
                        false,
                        false,
                        summarizeSegments(segments),
                        "标注 " + parsed.size() + " 段",
                        null,
                        System.currentTimeMillis() - startedAt
                );
                return new InternalAiSpeakerAttributeResponse(parsed, true, false);
            }
        }

        log.warn("[SpeakerAttribution] LLM 不可用或解析失败，降级为启发式判断");
        List<Attribution> fallback = heuristicAttribute(segments);
        aiCallLogService.log(
                "SPEAKER_ATTRIBUTION",
                callResult == null ? null : callResult.model(),
                false,
                true,
                false,
                summarizeSegments(segments),
                "降级启发式：" + fallback.size() + " 段",
                callResult == null ? null : callResult.errorMessage(),
                System.currentTimeMillis() - startedAt
        );
        return new InternalAiSpeakerAttributeResponse(fallback, false, true);
    }

    private String buildPrompt(List<InternalAiSpeakerAttributeRequest.Segment> segments) {
        StringBuilder p = new StringBuilder(SYSTEM_PROMPT);
        p.append("\n【本次问诊段落】\n");
        for (var seg : segments) {
            p.append(seg.seq()).append(". ").append(seg.text() == null ? "" : seg.text()).append("\n");
        }
        p.append("\n仅输出 JSON 数组，以 [ 开头。");
        return p.toString();
    }

    private List<Attribution> parseAttributions(String content, List<InternalAiSpeakerAttributeRequest.Segment> segments) {
        String jsonPart = extractJsonArray(content);
        if (jsonPart == null) return List.of();
        try {
            JsonNode root = objectMapper.readTree(jsonPart);
            if (!root.isArray()) return List.of();
            List<Attribution> result = new ArrayList<>();
            for (JsonNode node : root) {
                Integer seq = node.hasNonNull("seq") ? node.get("seq").asInt() : null;
                String speaker = node.hasNonNull("speaker") ? node.get("speaker").asText() : null;
                Double confidence = node.hasNonNull("confidence") ? node.get("confidence").asDouble() : null;
                if (seq == null || speaker == null) continue;
                String normalized = "doctor".equalsIgnoreCase(speaker) ? "doctor"
                        : "patient".equalsIgnoreCase(speaker) ? "patient" : null;
                if (normalized == null) continue;
                result.add(new Attribution(seq, normalized, confidence));
            }
            // 保证与输入段数量对齐 —— 缺失的段落用启发式补齐
            if (result.size() < segments.size()) {
                List<Attribution> heuristic = heuristicAttribute(segments);
                for (var h : heuristic) {
                    boolean exists = result.stream().anyMatch(r -> r.seq().equals(h.seq()));
                    if (!exists) result.add(h);
                }
                result.sort((a, b) -> Integer.compare(a.seq(), b.seq()));
            }
            return result;
        } catch (Exception ex) {
            log.warn("[SpeakerAttribution] JSON 解析失败: {}", ex.getMessage());
            return List.of();
        }
    }

    private String extractJsonArray(String content) {
        if (content == null) return null;
        String trimmed = content.trim();
        if (trimmed.startsWith("[")) return trimmed;
        Matcher m = JSON_ARRAY.matcher(trimmed);
        return m.find() ? m.group() : null;
    }

    /** LLM 不可用时的兜底：问号结尾 → 医生，其它 → 患者，问答交替兜底。 */
    private List<Attribution> heuristicAttribute(List<InternalAiSpeakerAttributeRequest.Segment> segments) {
        List<Attribution> out = new ArrayList<>();
        String previous = null;
        for (var seg : segments) {
            String text = seg.text() == null ? "" : seg.text().trim();
            String speaker;
            if (text.endsWith("？") || text.endsWith("?")) {
                speaker = "doctor";
            } else if (text.contains("查体") || text.contains("建议") || text.contains("诊断")) {
                speaker = "doctor";
            } else if ("doctor".equals(previous)) {
                speaker = "patient";
            } else {
                speaker = "patient";
            }
            out.add(new Attribution(seg.seq(), speaker, 0.5));
            previous = speaker;
        }
        return out;
    }

    private String summarizeSegments(List<InternalAiSpeakerAttributeRequest.Segment> segments) {
        StringBuilder sb = new StringBuilder("段数=").append(segments.size()).append("；首段：");
        if (!segments.isEmpty()) {
            String first = segments.get(0).text() == null ? "" : segments.get(0).text();
            sb.append(first.length() > 40 ? first.substring(0, 40) + "..." : first);
        }
        return sb.toString();
    }
}
