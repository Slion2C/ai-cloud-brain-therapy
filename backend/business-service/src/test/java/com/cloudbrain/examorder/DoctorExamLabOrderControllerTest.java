package com.cloudbrain.examorder;

import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.examorder.dto.ExamOrderCreateRequest;
import com.cloudbrain.examorder.dto.ExamOrderResponse;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import com.cloudbrain.laborder.dto.LabOrderCreateRequest;
import com.cloudbrain.laborder.dto.LabOrderResponse;
import com.cloudbrain.laborder.repository.LabItemRepository;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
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
import java.util.List;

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
class DoctorExamLabOrderControllerTest {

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

    @Autowired
    private ExamItemRepository examItemRepository;

    @Autowired
    private LabItemRepository labItemRepository;

    @Test
    void doctorCanCreateExamAndLabOrdersOnlyAfterOfficialMedicalRecord() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        Registration withoutRecord = inProgressRegistration();
        Long examItemId = examItemRepository.findByEnabledTrueOrderByNameAsc().get(0).getId();

        mockMvc.perform(post("/api/exam-order/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExamOrderCreateRequest(
                                withoutRecord.getId(),
                                withoutRecord.getPatient().getId(),
                                List.of(examItemId),
                                "胸闷待查",
                                "进一步明确病因",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        Registration registration = inProgressRegistration();
        saveMedicalRecord(registration);

        ExamOrderResponse examOrder = createExamOrder(doctorToken, registration, examItemId);
        assertThat(examOrder.status()).isEqualTo("PENDING");

        mockMvc.perform(post("/api/exam-order/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExamOrderCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                List.of(examItemId),
                                "胸闷待查",
                                "重复开单",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        Long labItemId = labItemRepository.findByEnabledTrueOrderByNameAsc().get(0).getId();
        LabOrderResponse labOrder = createLabOrder(doctorToken, registration, labItemId);
        assertThat(labOrder.status()).isEqualTo("PENDING");

        mockMvc.perform(post("/api/lab-order/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LabOrderCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                List.of(labItemId),
                                "胸闷待查",
                                "重复开单",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void nonOutpatientDoctorCannotCreateExamOrLabOrders() throws Exception {
        String examToken = loginDoctor("exam001");
        Registration registration = inProgressRegistration();
        saveMedicalRecord(registration);
        Long examItemId = examItemRepository.findByEnabledTrueOrderByNameAsc().get(0).getId();

        mockMvc.perform(post("/api/exam-order/create")
                        .header("Authorization", bearer(examToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExamOrderCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                List.of(examItemId),
                                "胸闷待查",
                                "进一步明确病因",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private ExamOrderResponse createExamOrder(String token, Registration registration, Long itemId) throws Exception {
        String response = mockMvc.perform(post("/api/exam-order/create")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExamOrderCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                List.of(itemId),
                                "胸闷待查",
                                "进一步明确病因",
                                ""
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<ExamOrderResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().get(0);
    }

    private LabOrderResponse createLabOrder(String token, Registration registration, Long itemId) throws Exception {
        String response = mockMvc.perform(post("/api/lab-order/create")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LabOrderCreateRequest(
                                registration.getId(),
                                registration.getPatient().getId(),
                                List.of(itemId),
                                "胸闷待查",
                                "进一步明确病因",
                                ""
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<LabOrderResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().get(0);
    }

    private Registration inProgressRegistration() {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Doctor doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow().getLinkedDoctor();
        Registration registration = new Registration(
                "REGTESTO" + System.nanoTime(),
                patient,
                department,
                doctor,
                LocalDate.now(),
                "12:00",
                "胸闷气短，伴心悸不适",
                "O" + System.nanoTime(),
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
                "建议完善检查。",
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
