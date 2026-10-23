package com.cloudbrain.notification;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationService notificationService;

    @Test
    void patientCanListAndMarkNotificationRead() throws Exception {
        String token = loginPatient();
        NotificationMessage message = notificationService.create(
                "PATIENT", 1L, "SYSTEM", "notification-test-title", "notification-test-content"
        );

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").isNumber())
                .andExpect(jsonPath("$.data.messages[*].title", hasItem("notification-test-title")));

        mockMvc.perform(post("/api/notifications/{notificationId}/read", message.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READ"));
    }

    @Test
    void notificationAckIsPersistedAndIdempotent() {
        NotificationMessage message = notificationService.create(
                "PATIENT", 1L, "SYSTEM", "notification-ack-title", "notification-ack-content"
        );

        NotificationMessage acked = notificationService.ack("PATIENT", 1L, message.getId());
        NotificationMessage ackedAgain = notificationService.ack("PATIENT", 1L, message.getId());

        assertThat(acked.getDeliveryStatus()).isEqualTo("ACKED");
        assertThat(acked.getAckedAt()).isNotNull();
        assertThat(ackedAgain.getDeliveryStatus()).isEqualTo("ACKED");
        assertThat(ackedAgain.getAckedAt()).isNotNull();
    }

    @Test
    void patientCanStartSseNotificationStream() throws Exception {
        String token = loginPatient();

        mockMvc.perform(get("/api/notifications/stream")
                        .header("Authorization", "Bearer " + token)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted());
    }

    private String loginPatient() throws Exception {
        String captchaToken = sendCaptcha();
        PatientLoginRequest loginRequest = new PatientLoginRequest(
                "patient001", "123456", "123456", captchaToken, false, "notification-test"
        );
        String response = mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Result<LoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().token();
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

    private record LoginResponse(String token) {
    }
}
