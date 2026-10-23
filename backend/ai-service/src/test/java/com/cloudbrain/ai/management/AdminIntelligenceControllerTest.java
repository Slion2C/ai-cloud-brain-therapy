package com.cloudbrain.ai.management;
import com.cloudbrain.ai.internal.controller.AdminIntelligenceController;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.internal.client.AdminIntelligenceClient.Request;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminIntelligenceControllerTest {
    @Test void unavailableAndEmptyModelResponsesAreNeverReportedAsGeneratedInsights() {
        var llm=mock(LlmClientService.class);var logs=mock(AiCallLogService.class);
        var controller=new AdminIntelligenceController(llm,logs);var request=new Request("OVERVIEW","{}","分析概览","");
        when(llm.chat(anyString())).thenReturn(LlmCallResult.failure("model",false,"unavailable"));
        var unavailable = controller.explain(request).data();
        assertThat(unavailable.modelUsed()).isFalse();
        assertThat(unavailable.text()).contains("unavailable");
        when(llm.chat(anyString())).thenReturn(LlmCallResult.success("model",""));
        assertThat(controller.explain(request).data().status()).isEqualTo("UNAVAILABLE");
        when(llm.chat(anyString())).thenReturn(LlmCallResult.success("model","所选范围数据不足。"));
        assertThat(controller.explain(request).data().modelUsed()).isTrue();
    }
}
