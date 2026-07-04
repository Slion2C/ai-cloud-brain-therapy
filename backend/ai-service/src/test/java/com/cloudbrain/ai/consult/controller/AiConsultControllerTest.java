package com.cloudbrain.ai.consult.controller;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.ai.consult.service.AiConsultChatService;
import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiConsultControllerTest {

    private final CurrentPatientService currentPatientService = mock(CurrentPatientService.class);
    private final AiConsultChatService aiConsultChatService = mock(AiConsultChatService.class);
    private final SseStreamService sseStreamService = mock(SseStreamService.class);
    private final AiConsultController controller = new AiConsultController(currentPatientService, aiConsultChatService, sseStreamService);

    @Test
    void chatWithValidRequestReturnsResponse() {
        var patient = new Patient("patient001", "hash", "小明", "13800138000");
        when(currentPatientService.requirePatient(any())).thenReturn(patient);
        when(aiConsultChatService.chat(any(), any())).thenReturn(
                new AiConsultChatResponse("session-1", "建议就诊神经内科", null, true,
                        1L, 1L, "呼吸内科", 1L, "张医生", null));

        var result = controller.chat("Bearer test-jwt", new AiConsultChatRequest("session-1", "头痛"));

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().reply()).contains("神经内科");
    }

    @Test
    void chatWithoutAuthThrowsException() {
        when(currentPatientService.requirePatient(any()))
                .thenThrow(new BusinessException(401, "未登录或 Token 缺失"));

        assertThatThrownBy(() -> controller.chat(null, new AiConsultChatRequest("session-1", "头痛")))
                .isInstanceOf(BusinessException.class);
    }
}
