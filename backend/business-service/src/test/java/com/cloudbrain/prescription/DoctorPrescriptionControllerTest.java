package com.cloudbrain.prescription;

import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCreateRequest;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.registration.domain.Registration;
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
class DoctorPrescriptionControllerTest {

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

    @Autowired
    private MedicalRecordRepository medicalRecordRepository;

    @Test
    void prescriptionRequiresOfficialMedicalRecordAndPreventsDuplicateCreate() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration noRecordRegistration = inProgressRegistration();

        mockMvc.perform(post("/api/prescription/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest(noRecordRegistration, "低风险"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        Registration registration = inProgressRegistration();
        saveMedicalRecord(registration);

        mockMvc.perform(post("/api/prescription/check")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PrescriptionCheckRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                "心悸待查",
                                normalItems()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowSubmit").value(true));

        PrescriptionResponse created = createPrescription(doctorToken, registration);
        assertThat(created.status()).isEqualTo("PENDING_DISPENSE");
        assertThat(created.items()).hasSize(1);

        mockMvc.perform(post("/api/prescription/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest(registration, "低风险"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/prescription/doctor/detail/{prescriptionId}", created.prescriptionId())
                        .header("Authorization", bearer(doctorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.prescriptionId").value(created.prescriptionId()));
    }

    @Test
    void highRiskPrescriptionCannotBeSubmitted() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration registration = inProgressRegistration();
        saveMedicalRecord(registration);

        mockMvc.perform(post("/api/prescription/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PrescriptionCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                "感染待查",
                                List.of(new PrescriptionItemRequest(
                                        "青霉素胶囊",
                                        "0.25g*24粒",
                                        "0.5g",
                                        "每日 3 次",
                                        "口服",
                                        "1 盒",
                                        "饭后服用"
                                )),
                                "高风险",
                                "存在禁忌",
                                "患者存在青霉素过敏史",
                                false,
                                false,
                                true
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void nonOutpatientDoctorCannotCreatePrescription() throws Exception {
        String labToken = loginDoctor("lab001");
        Registration registration = inProgressRegistration();
        saveMedicalRecord(registration);

        mockMvc.perform(post("/api/prescription/create")
                        .header("Authorization", bearer(labToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest(registration, "低风险"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private PrescriptionResponse createPrescription(String token, Registration registration) throws Exception {
        String response = mockMvc.perform(post("/api/prescription/create")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest(registration, "低风险"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<PrescriptionResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private PrescriptionCreateRequest createRequest(Registration registration, String riskLevel) {
        return new PrescriptionCreateRequest(
                registration.getId(),
                registration.getPatient().getId(),
                "心悸待查",
                normalItems(),
                riskLevel,
                "审核通过",
                "处方整体合理，请结合患者实际情况确认。",
                true,
                false,
                true
        );
    }

    private List<PrescriptionItemRequest> normalItems() {
        return List.of(new PrescriptionItemRequest(
                "美托洛尔片",
                "25mg*20片",
                "25mg",
                "每日 1 次",
                "口服",
                "1 盒",
                "遵医嘱"
        ));
    }

    private Registration inProgressRegistration() {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Doctor doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow().getLinkedDoctor();
        Registration registration = new Registration(
                "REGTESTP" + System.nanoTime(),
                patient,
                department,
                doctor,
                LocalDate.now(),
                "11:00",
                "胸闷气短，伴心悸不适",
                "P" + System.nanoTime(),
                0,
                0,
                LocalDateTime.now(),
                "到院支付",
                "门诊楼 3 层",
                "301 诊室"
        );
        registration.startVisit();
        return registrationRepository.save(registration);
    }

    private void saveMedicalRecord(Registration registration) {
        medicalRecordRepository.save(new MedicalRecord(
                registration.getPatient(),
                registration.getDoctor(),
                registration.getDepartment(),
                registration,
                "胸闷气短，伴心悸不适",
                "近 1 周活动后偶有胸闷。",
                "无重大既往史",
                "心率 78 次/分，律齐。",
                "心悸待查",
                "建议完善心电图检查。",
                true,
                true,
                LocalDateTime.now()
        ));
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
