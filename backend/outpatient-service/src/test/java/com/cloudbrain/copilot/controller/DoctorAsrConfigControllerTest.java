package com.cloudbrain.copilot.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DoctorAsrConfigControllerTest {

    private final OutpatientCurrentUserService users = mock(OutpatientCurrentUserService.class);
    private final AiInternalClient ai = mock(AiInternalClient.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new DoctorAsrConfigController(users, ai)).build();

    @Test
    void doctorReadsOnlyTheSanitizedAsrContract() throws Exception {
        when(users.requireDoctor("Bearer doctor-token")).thenReturn(doctor("doctor"));
        when(ai.adminAsrConfig()).thenReturn(new AiInternalClient.AsrConfigDetail(
                "dashscope.aliyuncs.com", "qwen3-asr-flash-realtime", true, "short-lived-session"));

        mvc.perform(get("/api/doctor/copilot/asr-config").header("Authorization", "Bearer doctor-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.baseUrl").value("dashscope.aliyuncs.com"))
                .andExpect(jsonPath("$.data.model").value("qwen3-asr-flash-realtime"))
                .andExpect(jsonPath("$.data.apiKeyConfigured").value(true))
                .andExpect(jsonPath("$.data.sessionToken").value("short-lived-session"))
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data.apiKey").doesNotExist());
        verify(ai, never()).adminAiConfig();
    }

    @Test
    void unconfiguredAsrRemainsUnavailableWithoutInventingACredential() throws Exception {
        when(users.requireDoctor("Bearer doctor-token")).thenReturn(doctor("doctor"));
        when(ai.adminAsrConfig()).thenReturn(new AiInternalClient.AsrConfigDetail(
                "dashscope.aliyuncs.com", "", false, null));

        mvc.perform(get("/api/doctor/copilot/asr-config").header("Authorization", "Bearer doctor-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.apiKeyConfigured").value(false))
                .andExpect(jsonPath("$.data.sessionToken").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"student", "exam", "lab", "pharmacy", "admin"})
    void otherDoctorRolesCannotReadAsrConfiguration(String roleId) throws Exception {
        when(users.requireDoctor("Bearer other-token")).thenReturn(doctor(roleId));

        mvc.perform(get("/api/doctor/copilot/asr-config").header("Authorization", "Bearer other-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(ai);
    }

    @Test
    void unauthenticatedRequestsCannotReadConfiguration() throws Exception {
        when(users.requireDoctor(null)).thenThrow(new BusinessException(401, "未登录或 Token 缺失"));

        mvc.perform(get("/api/doctor/copilot/asr-config"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ai);
    }

    @Test
    void patientOrDisabledAccountCannotReadConfiguration() throws Exception {
        when(users.requireDoctor("Bearer patient-token")).thenThrow(new BusinessException(403, "无访问权限"));

        mvc.perform(get("/api/doctor/copilot/asr-config").header("Authorization", "Bearer patient-token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(ai);
    }

    private CurrentDoctorContext doctor(String roleId) {
        return new CurrentDoctorContext(1L, "test", "test", roleId, roleId, "test", "test", 1L);
    }
}
