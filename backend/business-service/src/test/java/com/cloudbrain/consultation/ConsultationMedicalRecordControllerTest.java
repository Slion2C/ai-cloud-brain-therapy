package com.cloudbrain.consultation;

import com.cloudbrain.common.Result;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordGenerateRequest;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordSaveRequest;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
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
class ConsultationMedicalRecordControllerTest {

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
    void consultationGeneratesAndSavesOfficialMedicalRecord() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration registration = pendingRegistration();

        ConsultationSaveResponse consultation = saveConsultation(doctorToken, registration);
        Registration started = registrationRepository.findById(registration.getId()).orElseThrow();
        assertThat(started.getStatus()).isEqualTo("IN_PROGRESS");

        MedicalRecordDraftResponse draft = generateDraft(doctorToken, consultation.consultationId());
        assertThat(draft.mockUsed()).isTrue();
        assertThat(draft.chiefComplaint()).isNotBlank();

        MedicalRecordResponse saved = saveMedicalRecord(doctorToken, consultation.consultationId());
        assertThat(saved.doctorConfirmed()).isTrue();
        assertThat(saved.aiGenerated()).isTrue();
        assertThat(saved.diagnosis()).isEqualTo("心悸待查");
        assertThat(medicalRecordRepository.findByRegistrationId(registration.getId())).isPresent();

        mockMvc.perform(post("/api/consultation/save")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConsultationSaveRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                "重复问诊",
                                "重复",
                                "无",
                                "无",
                                "重复",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(get("/api/medical-record/doctor/list")
                        .header("Authorization", bearer(doctorToken))
                        .param("patientId", String.valueOf(registration.getPatient().getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.recordId==" + saved.recordId() + ")]").isNotEmpty());
    }

    @Test
    void nonOutpatientDoctorCannotSaveConsultation() throws Exception {
        String examToken = loginDoctor("exam001");
        Registration registration = pendingRegistration();

        mockMvc.perform(post("/api/consultation/save")
                        .header("Authorization", bearer(examToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConsultationSaveRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                "胸闷",
                                "1 天",
                                "无",
                                "无",
                                "待查",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private ConsultationSaveResponse saveConsultation(String token, Registration registration) throws Exception {
        String response = mockMvc.perform(post("/api/consultation/save")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConsultationSaveRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                "胸闷气短，伴心悸不适",
                                "近 1 周活动后偶有胸闷，休息后可缓解。",
                                "无重大既往史",
                                "心率 78 次/分，律齐。",
                                "心悸待查",
                                "建议完善心电图检查"
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<ConsultationSaveResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private MedicalRecordDraftResponse generateDraft(String token, Long consultationId) throws Exception {
        String response = mockMvc.perform(post("/api/medical-record/generate")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MedicalRecordGenerateRequest(consultationId))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<MedicalRecordDraftResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private MedicalRecordResponse saveMedicalRecord(String token, Long consultationId) throws Exception {
        String response = mockMvc.perform(post("/api/medical-record/save")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MedicalRecordSaveRequest(
                                consultationId,
                                "胸闷气短，伴心悸不适",
                                "近 1 周活动后偶有胸闷，休息后可缓解。",
                                "无重大既往史",
                                "心率 78 次/分，律齐。",
                                "心悸待查",
                                "建议完善心电图检查，规律作息，必要时复诊。",
                                true
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<MedicalRecordResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private Registration pendingRegistration() {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Doctor doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow().getLinkedDoctor();
        Registration registration = new Registration(
                "REGTESTC" + System.nanoTime(),
                patient,
                department,
                doctor,
                LocalDate.now(),
                "10:00",
                "胸闷气短，伴心悸不适",
                "C" + System.nanoTime(),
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
