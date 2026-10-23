package com.cloudbrain.registration;

import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.DoctorPatientDetailResponse;
import com.cloudbrain.registration.repository.RegistrationRepository;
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
import java.time.LocalDateTime;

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
class DoctorPatientQueueControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PatientRepository patientRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private DoctorAccountRepository doctorAccountRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Test
    void doctorQueueAndDetailUseCurrentDoctorRegistrationData() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration registration = pendingRegistration();

        mockMvc.perform(get("/api/registration/doctor/list")
                        .header("Authorization", bearer(doctorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.registrationId==" + registration.getId() + ")]").isNotEmpty());

        DoctorPatientDetailResponse detail = doctorDetail(doctorToken, registration.getId());
        assertThat(detail.registration().registrationId()).isEqualTo(registration.getId());
        assertThat(detail.visitActions().canStartConsultation()).isTrue();
        assertThat(detail.visitActions().canCreatePrescription()).isFalse();
        assertThat(detail.visitActions().readonly()).isFalse();
    }

    @Test
    void completeVisitRequiresInProgressAndSavedMedicalRecord() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration registration = pendingRegistration();

        mockMvc.perform(post("/api/registration/doctor/complete")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registrationId\":" + registration.getId() + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void nonOutpatientDoctorCannotAccessQueue() throws Exception {
        String examToken = loginDoctor("exam001");

        mockMvc.perform(get("/api/registration/doctor/list")
                        .header("Authorization", bearer(examToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private DoctorPatientDetailResponse doctorDetail(String token, Long registrationId) throws Exception {
        String response = mockMvc.perform(get("/api/registration/doctor/detail/{registrationId}", registrationId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<DoctorPatientDetailResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private Registration pendingRegistration() {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Doctor doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow().getLinkedDoctor();
        Registration registration = new Registration(
                "REGTESTQ" + System.nanoTime(),
                patient,
                department,
                doctor,
                LocalDate.now(),
                "09:00",
                "胸闷气短，伴心悸不适",
                "T" + System.nanoTime(),
                0,
                0,
                LocalDateTime.now(),
                "到院支付",
                "门诊楼 3 层",
                "301 诊室"
        );
        return registrationRepository.save(registration);
    }

    private String loginDoctor(String username) throws Exception {
        String response = mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest(username, "123456"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<DoctorLoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().token();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
