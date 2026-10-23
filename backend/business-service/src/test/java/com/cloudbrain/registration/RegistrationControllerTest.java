package com.cloudbrain.registration;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.department.dto.DepartmentResponse;
import com.cloudbrain.doctor.dto.DoctorResponse;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.registration.dto.QueueEstimateResponse;
import com.cloudbrain.registration.dto.RegistrationCancelRequest;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "cloudbrain.embedding.api-key=",
        "cloudbrain.chroma.base-url=http://localhost:18000",
        "cloudbrain.llm.api-key="
})
@AutoConfigureMockMvc
class RegistrationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void departmentAndDoctorListReturnEnabledData() throws Exception {
        String authorization = loginAuthorization();

        List<DepartmentResponse> departments = getDepartments(authorization);
        assertThat(departments).isNotEmpty();

        List<DoctorResponse> doctors = getDoctors(authorization, departments.get(0).departmentId());
        assertThat(doctors).isNotEmpty();
        assertThat(doctors).allMatch(doctor -> doctor.departmentId().equals(departments.get(0).departmentId()));
    }

    @Test
    void createDetailListAndCancelRegistration() throws Exception {
        String authorization = loginAuthorization();
        DepartmentResponse department = getDepartments(authorization).get(0);
        DoctorResponse doctor = getDoctors(authorization, department.departmentId()).get(0);
        String visitDate = LocalDate.now().plusDays(1).toString();

        QueueEstimateResponse estimate = estimate(authorization, doctor.doctorId(), visitDate, "09:00");
        assertThat(estimate.averageCallIntervalMinutes()).isEqualTo(8);
        assertThat(estimate.queueAheadCount()).isZero();

        RegistrationResponse created = create(authorization, department.departmentId(), doctor.doctorId(), visitDate, "09:00");
        assertThat(created.registrationNo()).startsWith("REG");
        assertThat(created.queueNo()).startsWith("A");
        assertThat(created.status()).isEqualTo("PENDING");
        assertThat(created.paymentStatus()).isEqualTo("PAID");
        assertThat(created.estimatedWaitMinutes()).isZero();

        RegistrationResponse detail = detail(authorization, created.registrationId());
        assertThat(detail.registrationId()).isEqualTo(created.registrationId());
        assertThat(detail.departmentName()).isEqualTo(department.name());
        assertThat(detail.doctorName()).isEqualTo(doctor.name());

        List<RegistrationResponse> list = list(authorization);
        assertThat(list).anyMatch(registration -> registration.registrationId().equals(created.registrationId()));

        QueueEstimateResponse nextEstimate = estimate(authorization, doctor.doctorId(), visitDate, "09:00");
        assertThat(nextEstimate.queueAheadCount()).isGreaterThanOrEqualTo(1);
        assertThat(nextEstimate.estimatedWaitMinutes()).isGreaterThanOrEqualTo(8);

        RegistrationResponse cancelled = cancel(authorization, created.registrationId());
        assertThat(cancelled.status()).isEqualTo("CANCELLED");

        mockMvc.perform(post("/api/registration/cancel")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationCancelRequest(created.registrationId()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createWithoutTokenFails() throws Exception {
        mockMvc.perform(post("/api/registration/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationCreateRequest(
                                1L, 1L, LocalDate.now().plusDays(1).toString(), "09:00", "鑳搁椃", "寰俊鏀粯"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    private List<DepartmentResponse> getDepartments(String authorization) throws Exception {
        String response = mockMvc.perform(get("/api/department/list")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<List<DepartmentResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private List<DoctorResponse> getDoctors(String authorization, Long departmentId) throws Exception {
        String response = mockMvc.perform(get("/api/doctor/list")
                        .header("Authorization", authorization)
                        .param("departmentId", String.valueOf(departmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<List<DoctorResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private QueueEstimateResponse estimate(String authorization, Long doctorId, String visitDate, String timeSlot) throws Exception {
        String response = mockMvc.perform(get("/api/registration/queue-estimate")
                        .header("Authorization", authorization)
                        .param("doctorId", String.valueOf(doctorId))
                        .param("visitDate", visitDate)
                        .param("timeSlot", timeSlot))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<QueueEstimateResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private RegistrationResponse create(String authorization,
                                        Long departmentId,
                                        Long doctorId,
                                        String visitDate,
                                        String timeSlot) throws Exception {
        RegistrationCreateRequest request = new RegistrationCreateRequest(
                departmentId, doctorId, visitDate, timeSlot, "鑳搁椃姘旂煭", "寰俊鏀粯"
        );
        String response = mockMvc.perform(post("/api/registration/create")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<RegistrationResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private RegistrationResponse detail(String authorization, Long registrationId) throws Exception {
        String response = mockMvc.perform(get("/api/registration/detail/{registrationId}", registrationId)
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<RegistrationResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private List<RegistrationResponse> list(String authorization) throws Exception {
        String response = mockMvc.perform(get("/api/registration/list").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<List<RegistrationResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private RegistrationResponse cancel(String authorization, Long registrationId) throws Exception {
        String response = mockMvc.perform(post("/api/registration/cancel")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationCancelRequest(registrationId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<RegistrationResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private String loginAuthorization() throws Exception {
        String captchaToken = sendCaptcha();
        PatientLoginRequest loginRequest = new PatientLoginRequest(
                "patient001", "123456", "123456", captchaToken, false, "registration-test-device"
        );
        String response = mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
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
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Result<CaptchaSendResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().captchaToken();
    }
}

