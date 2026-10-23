package com.cloudbrain.ai.functioncall;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AiFunctionCallControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private DoctorAccountRepository doctorAccountRepository;

    @Autowired
    private AdminAccountRepository adminAccountRepository;

    @Autowired
    private PatientRepository patientRepository;

    @Test
    void unauthenticatedRequestReturnsUnauthorizedCode() throws Exception {
        mockMvc.perform(post("/api/ai/function-call")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("TRIAGE", "chest tightness, recommend department", Map.of()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void patientTokenCannotUseFunctionCallingDebugEndpoint() throws Exception {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        String token = jwtTokenService.createPatientToken(patient.getId(), patient.getUsername());

        mockMvc.perform(post("/api/ai/function-call")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("TRIAGE", "chest tightness, recommend department", Map.of()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void doctorCanCallReadOnlyDepartmentDoctorTools() throws Exception {
        DoctorAccount doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow();
        String token = jwtTokenService.createDoctorToken(doctor.getId(), doctor.getUsername(), doctor.getRoleId());

        mockMvc.perform(post("/api/ai/function-call")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("TRIAGE", "chest tightness, recommend department and doctor", Map.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.mockUsed").value(true))
                .andExpect(jsonPath("$.data.toolCalls", not(empty())))
                .andExpect(jsonPath("$.data.toolCalls[0].toolName").value("department_doctor_query"));
    }

    @Test
    void adminCanCallPatientClinicalContextTool() throws Exception {
        AdminAccount admin = adminAccountRepository.findByUsername("admin").orElseThrow();
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        String token = jwtTokenService.createAdminToken(admin.getId(), admin.getUsername(), admin.getRoleId());

        mockMvc.perform(post("/api/ai/function-call")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request("HEALTH_ADVICE", "generate lifestyle and diet advice", Map.of("patientId", patient.getId())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.toolCalls", not(empty())))
                .andExpect(jsonPath("$.data.toolCalls[0].toolName").value("patient_clinical_context_query"));
    }

    private Map<String, Object> request(String scene, String prompt, Map<String, Long> contextIds) {
        return Map.of(
                "scene", scene,
                "prompt", prompt,
                "contextIds", contextIds
        );
    }
}