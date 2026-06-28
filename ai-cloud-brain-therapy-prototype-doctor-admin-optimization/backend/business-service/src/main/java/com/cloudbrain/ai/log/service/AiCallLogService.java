package com.cloudbrain.ai.log.service;

import com.cloudbrain.ai.log.domain.AiCallLog;
import com.cloudbrain.ai.log.repository.AiCallLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiCallLogService {

    private final AiCallLogRepository repository;

    public AiCallLogService(AiCallLogRepository repository) {
        this.repository = repository;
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
        try {
            repository.save(new AiCallLog(
                    scene,
                    model,
                    modelUsed,
                    mockUsed,
                    ragUsed,
                    abbreviate(requestSummary),
                    abbreviate(responseSummary),
                    abbreviate(errorMessage),
                    durationMillis
            ));
        } catch (RuntimeException ignored) {
            // AI 调用日志不能影响主业务流程。
        }
    }

    private String abbreviate(String value) {
        if (value == null || value.length() <= 2000) {
            return value;
        }
        return value.substring(0, 2000);
    }
}
