package com.cloudbrain.ai.log.service;

import com.cloudbrain.ai.log.domain.AiCallLog;
import com.cloudbrain.ai.log.repository.AiCallLogRepository;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AiCallLogServiceTest {

    @Test
    void persistsOnlyOperationalMetadataAndNeverPromptOrResponseText() {
        AiCallLogRepository repository = mock(AiCallLogRepository.class);
        AiCallLogService service = new AiCallLogService(repository);

        service.log("LLM_CHAT", "test-model", true, false, false,
                "患者张三，电话 13812345678，完整病历 prompt",
                "模型返回：张三的检查结果和诊疗建议",
                "解析患者张三失败", 42);

        ArgumentCaptor<AiCallLog> captor = ArgumentCaptor.forClass(AiCallLog.class);
        verify(repository).save(captor.capture());
        AiCallLog saved = captor.getValue();
        assertThat(saved.getRequestSummary()).contains("输入已脱敏").doesNotContain("张三", "13812345678", "完整病历");
        assertThat(saved.getResponseSummary()).contains("输出已脱敏").doesNotContain("张三", "检查结果");
        assertThat(saved.getErrorMessage()).contains("错误已脱敏").doesNotContain("张三");
    }

    @Test
    void storesStructuredEvidenceTraceWithoutClinicalContent() {
        AiCallLogRepository repository = mock(AiCallLogRepository.class);
        AiCallLogService service = new AiCallLogService(repository);
        AiEvidenceSummary summary = new AiEvidenceSummary("REVIEW_REQUIRED", "RAG", 2, 1, 1,
                false, java.util.List.of("UNSUPPORTED_CLAIM"), "trace-1");

        service.log("TRIAGE_CONVERSATION", "model", true, false, true,
                "患者原文", "模型原文", null, 12, summary);

        ArgumentCaptor<AiCallLog> captor = ArgumentCaptor.forClass(AiCallLog.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEvidenceTraceJson()).contains("REVIEW_REQUIRED", "trace-1")
                .doesNotContain("患者原文", "模型原文");
    }
}
