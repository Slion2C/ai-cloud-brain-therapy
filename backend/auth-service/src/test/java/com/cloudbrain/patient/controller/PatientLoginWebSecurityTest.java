package com.cloudbrain.patient.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.GlobalExceptionHandler;
import com.cloudbrain.patient.service.PatientAuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PatientLoginWebSecurityTest {

    private PatientAuthService patientAuthService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        patientAuthService = mock(PatientAuthService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new PatientAuthController(patientAuthService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void rejectsMissingCredentialsWithValidationError() throws Exception {
        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void rejectsMalformedJsonWithoutExposingServerDetails() throws Exception {
        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求体格式错误"));
    }

    @Test
    void injectionAndXssPayloadsAreHandledAsOrdinaryInvalidCredentialsWithoutReflection() throws Exception {
        when(patientAuthService.login(any(), anyString()))
                .thenThrow(new BusinessException(400, "账号或密码错误"));
        String payload = "{\"username\":\"' OR '1'='1<script>alert(1)</script>\",\"password\":\"x\"}";
        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("账号或密码错误"));
    }

    @Test
    void rejectsInvalidLoginModeAsBadRequest() throws Exception {
        when(patientAuthService.login(any(), anyString()))
                .thenThrow(new BusinessException(400, "不支持的登录方式"));
        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"patient001\",\"password\":\"x\",\"loginMode\":\"OTHER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不支持的登录方式"));
    }
}
