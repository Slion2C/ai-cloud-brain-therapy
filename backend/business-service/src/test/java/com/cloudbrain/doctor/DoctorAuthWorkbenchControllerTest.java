package com.cloudbrain.doctor;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DoctorAuthWorkbenchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void allDemoDoctorAccountsCanLogin() throws Exception {
        assertDoctorLogin("doctor001", "doctor");
        assertDoctorLogin("exam001", "exam");
        assertDoctorLogin("lab001", "lab");
        assertDoctorLogin("pharmacy001", "pharmacy");
    }

    @Test
    void wrongDoctorLoginFails() throws Exception {
        mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest("missing", "123456"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(404));

        mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest("doctor001", "bad"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void doctorTokenCanAccessWorkbenchAndStatistics() throws Exception {
        String token = loginDoctor("doctor001");

        mockMvc.perform(get("/api/doctor/today-statistics")
                        .header("Authorization", "Bearer " + token)
                        .param("roleId", "doctor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingCount", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.data.pendingPrescriptionReviewCount", greaterThanOrEqualTo(0)));

        mockMvc.perform(get("/api/doctor/workbench")
                        .header("Authorization", "Bearer " + token)
                        .param("roleId", "pharmacy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statistics.pendingCount", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.data.recentPatients").isArray())
                .andExpect(jsonPath("$.data.quickActions").isArray());
    }

    @Test
    void workbenchRejectsMissingOrPatientToken() throws Exception {
        mockMvc.perform(get("/api/doctor/workbench"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        String patientToken = loginPatient();
        mockMvc.perform(get("/api/doctor/workbench")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private void assertDoctorLogin(String username, String roleId) throws Exception {
        mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest(username, "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.doctor.username").value(username))
                .andExpect(jsonPath("$.data.doctor.roleId").value(roleId));
    }

    private String loginDoctor(String username) throws Exception {
        String response = mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest(username, "123456"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Result<DoctorLoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().token();
    }

    private String loginPatient() throws Exception {
        String captcha = sendCaptcha();
        PatientLoginRequest request = new PatientLoginRequest(
                "patient001", "123456", "123456", captcha, false, "doctor-test-device"
        );
        String response = mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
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

