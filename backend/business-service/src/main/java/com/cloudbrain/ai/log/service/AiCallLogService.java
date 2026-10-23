package com.cloudbrain.ai.log.service;

import com.cloudbrain.ai.log.domain.AiCallLog;
import com.cloudbrain.ai.log.repository.AiCallLogRepository;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiCallLogService {

    private final AiCallLogRepository repository;
    private final ObjectMapper objectMapper;

    public AiCallLogService(AiCallLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public AiCallLogService(AiCallLogRepository repository) {
        this(repository, new ObjectMapper());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String scene,
                    String model,
                    boolean modelUsed,
                    boolean mockUsed,
                    boolean ragUsed,
                    String requestSummary,
                    String responseSummary,
                    String errorMessage,
                    long durationMillis) {
        log(scene, model, modelUsed, mockUsed, ragUsed, requestSummary, responseSummary, errorMessage,
                durationMillis, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String scene,
                    String model,
                    boolean modelUsed,
                    boolean mockUsed,
                    boolean ragUsed,
                    String requestSummary,
                    String responseSummary,
                    String errorMessage,
                    long durationMillis,
                    AiEvidenceSummary evidenceSummary) {
        try {
            repository.save(new AiCallLog(
                    scene,
                    model,
                    modelUsed,
                    mockUsed,
                    ragUsed,
                    safeSummary("输入", requestSummary),
                    safeSummary("输出", responseSummary),
                    safeSummary("错误", errorMessage),
                    durationMillis,
                    traceJson(evidenceSummary)
            ));
        } catch (RuntimeException ignored) {
            // AI 调用日志不能影响主业务流程。
        }
    }

    private String traceJson(AiEvidenceSummary summary) {
        if (summary == null) return null;
        try {
            return objectMapper.writeValueAsString(summary);
        } catch (JsonProcessingException ignored) {
            return "{\"gate\":\"REVIEW_REQUIRED\",\"reasonCodes\":[\"TRACE_SERIALIZATION_FAILED\"]}";
        }
    }

    private String safeSummary(String label, String value) {
        if (value == null || value.isBlank()) {
            return value == null ? null : label + "为空";
        }
        int chars = value.codePointCount(0, value.length());
        int lines = 1;
        for (int i = 0; i < value.length(); i++) if (value.charAt(i) == '\n') lines++;
        String category = "错误".equals(label) ? "，类别=" + errorCategory(value) : "";
        return label + "已脱敏（字符数=" + chars + "，行数=" + lines + category + "）";
    }

    private String errorCategory(String value) {
        String normalized = value.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("timeout") || normalized.contains("超时")) return "TIMEOUT";
        if (normalized.contains("network") || normalized.contains("网络") || normalized.contains("连接")) return "NETWORK";
        if (normalized.contains("json") || normalized.contains("解析") || normalized.contains("格式")) return "INVALID_OUTPUT";
        if (normalized.contains("401") || normalized.contains("403") || normalized.contains("权限")) return "AUTHORIZATION";
        if (normalized.contains("429") || normalized.contains("限流") || normalized.contains("配额")) return "RATE_LIMIT";
        return "UNCLASSIFIED";
    }
}
