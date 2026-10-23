package com.cloudbrain.patient;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PatientAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void loginIgnoresLegacyRememberPasswordFlag() throws Exception {
        String token = sendCaptcha();
        PatientLoginRequest loginRequest = new PatientLoginRequest(
                "patient001", "123456", "123456", token, true, "device-a"
        );

        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.patient.username").value("patient001"));
    }

    @Test
    void legacyRememberPasswordEndpointsAreRemoved() throws Exception {
        mockMvc.perform(get("/api/patient/remember-password")
                        .param("deviceId", "device-a"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/patient/remember-password")
                        .param("deviceId", "device-a"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithWrongCaptchaFails() throws Exception {
        String token = sendCaptcha();
        PatientLoginRequest loginRequest = new PatientLoginRequest(
                "patient001", "123456", "000000", token, true, "device-b"
        );

        mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private String sendCaptcha() throws Exception {
        CaptchaSendRequest request = new CaptchaSendRequest("13812345678");
        String response = mockMvc.perform(post("/api/auth/captcha/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Result<CaptchaSendResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().captchaToken();
    }
}
