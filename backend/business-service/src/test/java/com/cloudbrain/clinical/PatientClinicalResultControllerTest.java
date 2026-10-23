package com.cloudbrain.clinical;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabItemRepository;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.domain.LabResult;
import com.cloudbrain.labresult.dto.LabResultResponse;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "cloudbrain.embedding.api-key=",
        "cloudbrain.chroma.base-url=http://localhost:18000",
        "cloudbrain.llm.api-key="
})
@AutoConfigureMockMvc
class PatientClinicalResultControllerTest {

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
    private ExamResultRepository examResultRepository;

    @Autowired
    private LabItemRepository labItemRepository;

    @Autowired
    private LabOrderRepository labOrderRepository;

    @Autowired
    private LabResultRepository labResultRepository;

    @Test
    void patientCanReadRealExamAndLabResultsFromDatabase() throws Exception {
        String patientToken = loginPatient();
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findAll().stream().findFirst().orElseThrow();
        Doctor doctor = doctorAccountRepository.findByUsername("doctor001").orElseThrow().getLinkedDoctor();
        Registration registration = registration(patient, department, doctor);

        ExamResult examResult = examResultRepository.save(new ExamResult(
                patient,
                doctor,
                department,
                registration,
                "EXAMTEST" + System.nanoTime(),
                "心电图",
                "检查",
                LocalDateTime.now(),
                "窦性心律，未见明显异常",
                "未见明显异常",
                "建议结合临床症状随访",
                "AI 辅助解释：当前检查未见明显异常，仍需结合医生判断。",
                "EXAM_DOCTOR_ENTRY"
        ));

        LabOrder labOrder = labOrderRepository.save(new LabOrder(
                "LABOTEST" + System.nanoTime(),
                patient,
                doctor,
                department,
                registration,
                labItemRepository.findByEnabledTrueOrderByNameAsc().get(0),
                "感染待查",
                "明确炎症指标",
                ""
        ));
        LabResult labResult = labResultRepository.save(new LabResult(
                patient,
                doctor,
                department,
                registration,
                labOrder,
                labOrder.getOrderNo(),
                labOrder.getLabItem().getName(),
                labOrder.getLabItem().getSampleType(),
                LocalDateTime.now(),
                "白细胞轻度升高",
                "WBC ↑",
                "提示可能存在感染或炎症反应",
                "AI 辅助解释：白细胞升高常见于感染或炎症，应结合症状复查。",
                "LAB_DOCTOR_ENTRY"
        ));

        List<ExamResultResponse> examResults = examResults(patientToken);
        assertThat(examResults).anySatisfy(item -> {
            assertThat(item.examId()).isEqualTo(examResult.getId());
            assertThat(item.source()).isEqualTo("EXAM_DOCTOR_ENTRY");
            assertThat(item.aiInterpretation()).contains("AI 辅助解释");
        });

        List<LabResultResponse> labResults = labResults(patientToken);
        assertThat(labResults).anySatisfy(item -> {
            assertThat(item.labId()).isEqualTo(labResult.getId());
            assertThat(item.source()).isEqualTo("LAB_DOCTOR_ENTRY");
            assertThat(item.aiInterpretation()).contains("AI 辅助解释");
        });
    }

    @Test
    void patientClinicalResultEndpointsRequirePatientToken() throws Exception {
        mockMvc.perform(get("/api/exam-result/list"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/lab-result/list"))
                .andExpect(status().isUnauthorized());
    }

    private List<ExamResultResponse> examResults(String token) throws Exception {
        String response = mockMvc.perform(get("/api/exam-result/list")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<ExamResultResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private List<LabResultResponse> labResults(String token) throws Exception {
        String response = mockMvc.perform(get("/api/lab-result/list")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<LabResultResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private Registration registration(Patient patient, Department department, Doctor doctor) {
        Registration registration = new Registration(
                "REGTESTR" + System.nanoTime(),
                patient,
                department,
                doctor,
                LocalDate.now(),
                "13:00",
                "胸闷气短，伴心悸不适",
                "R" + System.nanoTime(),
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

    private String loginPatient() throws Exception {
        String captchaToken = sendCaptcha();
        String response = mockMvc.perform(post("/api/patient/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PatientLoginRequest(
                                "patient001",
                                "123456",
                                "123456",
                                captchaToken,
                                false,
                                "clinical-result-test"
                        ))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<PatientLoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().token();
    }

    private String sendCaptcha() throws Exception {
        String response = mockMvc.perform(post("/api/auth/captcha/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CaptchaSendRequest("13812345678"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<CaptchaSendResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().captchaToken();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
