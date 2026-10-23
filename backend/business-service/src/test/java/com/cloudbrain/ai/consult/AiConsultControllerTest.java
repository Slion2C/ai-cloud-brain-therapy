package com.cloudbrain.ai.consult;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.triage.repository.TriageMessageRepository;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.cloudbrain.triage.repository.TriageSessionRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "cloudbrain.embedding.api-key=",
        "cloudbrain.chroma.base-url=http://localhost:18000",
        "cloudbrain.llm.api-key="
})
@AutoConfigureMockMvc
class AiConsultControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TriageSessionRepository triageSessionRepository;

    @Autowired
    private TriageMessageRepository triageMessageRepository;

    @Autowired
    private TriageResultRepository triageResultRepository;

    @Test
    void chatWithoutTokenFails() throws Exception {
        mockMvc.perform(post("/api/ai/consult/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiConsultChatRequest(null, "chest tightness"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void firstChatCreatesSessionAndAsksNextQuestion() throws Exception {
        AiConsultChatResponse response = chat(loginAuthorization("ai-consult-device-a"), null, "chest tightness");

        assertThat(response.sessionId()).startsWith("triage-");
        assertThat(response.completed()).isFalse();
        assertThat(response.questionKey()).isEqualTo("duration");
        assertThat(response.collectedInfo().symptomDescription()).isEqualTo("chest tightness");
        assertThat(triageSessionRepository.findBySessionId(response.sessionId())).isPresent();
    }

    @Test
    void invalidAgeKeepsAskingAge() throws Exception {
        String authorization = loginAuthorization("ai-consult-device-b");
        AiConsultChatResponse response = chat(authorization, null, "chest tightness");
        response = chat(authorization, response.sessionId(), "2 days");
        response = chat(authorization, response.sessionId(), "not-a-number");

        assertThat(response.completed()).isFalse();
        assertThat(response.questionKey()).isEqualTo("age");
    }

    @Test
    void chatPersistsPatientAndAiMessages() throws Exception {
        String authorization = loginAuthorization("ai-consult-device-c");
        AiConsultChatResponse response = chat(authorization, null, "chest tightness");

        assertThat(triageMessageRepository.findAll())
                .anyMatch(message -> "PATIENT".equals(message.getRole()))
                .anyMatch(message -> "AI".equals(message.getRole()));
        assertThat(triageResultRepository.findAll()).isNotNull();
    }

    private AiConsultChatResponse chat(String authorization, String sessionId, String message) throws Exception {
        String response = mockMvc.perform(post("/api/ai/consult/chat")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiConsultChatRequest(sessionId, message))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<AiConsultChatResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private String loginAuthorization(String deviceId) throws Exception {
        String captchaToken = sendCaptcha();
        PatientLoginRequest loginRequest = new PatientLoginRequest(
                "patient001", "123456", "123456", captchaToken, false, deviceId
        );
        String response = mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<PatientLoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return "Bearer " + result.data().token();
    }

    private String sendCaptcha() throws Exception {
        CaptchaSendRequest request = new CaptchaSendRequest("13812345678");
        String response = mockMvc.perform(post("/api/auth/captcha/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<CaptchaSendResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().captchaToken();
    }
}
