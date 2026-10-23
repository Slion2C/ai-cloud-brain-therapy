package com.cloudbrain.laborder;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.laborder.dto.DoctorLabResultResponse;
import com.cloudbrain.laborder.dto.LabOrderCompleteRequest;
import com.cloudbrain.laborder.dto.LabOrderCreateRequest;
import com.cloudbrain.laborder.dto.LabOrderResponse;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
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
class LabDoctorOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private DoctorAccountRepository doctorAccountRepository;

    @Autowired
    private LabResultRepository labResultRepository;

    @Autowired
    private MedicalRecordRepository medicalRecordRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void labOrderFlowsThroughDatabaseAndResultBackToDoctor() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        String labToken = loginDoctor("lab001");
        Registration registration = activeRegistration();
        cleanExistingLabOrders(registration.getId());
        ensureOfficialMedicalRecord(registration);

        LabOrderResponse created = createLabOrder(doctorToken, registration);
        assertThat(created.status()).isEqualTo("PENDING");

        mockMvc.perform(post("/api/lab-order/lab-doctor/start")
                        .header("Authorization", bearer(labToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LabOrderCompleteRequest(
                                created.orderId(), null, null, null, null, null
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROCESSING"));

        mockMvc.perform(post("/api/lab-order/lab-doctor/complete")
                        .header("Authorization", bearer(labToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LabOrderCompleteRequest(
                                created.orderId(),
                                "血常规白细胞轻度升高",
                                "白细胞偏高",
                                "提示可能存在感染或炎症反应",
                                "",
                                "检验完成"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resultSummary").value("血常规白细胞轻度升高"));

        assertThat(labResultRepository.findByLabOrderId(created.orderId())).isPresent();

        List<DoctorLabResultResponse> results = doctorLabResults(doctorToken, registration.getId());
        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.orderId()).isEqualTo(created.orderId());
                    assertThat(result.orderStatus()).isEqualTo("COMPLETED");
                    assertThat(result.resultSummary()).isEqualTo("血常规白细胞轻度升高");
                    assertThat(result.aiInterpretation()).isNotBlank();
                });

        mockMvc.perform(post("/api/lab-order/lab-doctor/complete")
                        .header("Authorization", bearer(labToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LabOrderCompleteRequest(
                                created.orderId(),
                                "重复录入",
                                "白细胞偏高",
                                "重复",
                                "",
                                ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void labDoctorEndpointRejectsWrongRoleAndBadOptionalParams() throws Exception {
        String doctorToken = loginDoctor("doctor001");

        mockMvc.perform(get("/api/lab-order/lab-doctor/list")
                        .header("Authorization", bearer(doctorToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/lab-order/doctor/result-list")
                        .header("Authorization", bearer(doctorToken))
                        .param("patientId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数格式错误：patientId"));
    }

    private LabOrderResponse createLabOrder(String doctorToken, Registration registration) throws Exception {
        LabOrderCreateRequest request = new LabOrderCreateRequest(
                registration.getId(),
                registration.getPatient().getId(),
                List.of(1L),
                "胸闷待查",
                "进一步明确炎症指标",
                "测试开立检验申请"
        );
        String response = mockMvc.perform(post("/api/lab-order/create")
                        .header("Authorization", bearer(doctorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("PENDING"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<LabOrderResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().get(0);
    }

    private List<DoctorLabResultResponse> doctorLabResults(String doctorToken, Long registrationId) throws Exception {
        String response = mockMvc.perform(get("/api/lab-order/doctor/result-list")
                        .header("Authorization", bearer(doctorToken))
                        .param("registrationId", String.valueOf(registrationId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<DoctorLabResultResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private Registration activeRegistration() {
        DoctorAccount doctorAccount = doctorAccountRepository.findByUsername("doctor001").orElseThrow();
        Long linkedDoctorId = doctorAccount.getLinkedDoctor().getId();
        Registration registration = registrationRepository.findAll().stream()
                .filter(item -> item.getDoctor() != null && linkedDoctorId.equals(item.getDoctor().getId()))
                .filter(item -> "PENDING".equals(item.getStatus()) || "IN_PROGRESS".equals(item.getStatus()))
                .findFirst()
                .orElseThrow();
        registration.startVisit();
        return registrationRepository.save(registration);
    }

    private void cleanExistingLabOrders(Long registrationId) {
        jdbcTemplate.update("delete from lab_result where registration_id = ?", registrationId);
        jdbcTemplate.update("delete from lab_order where registration_id = ?", registrationId);
    }

    private void ensureOfficialMedicalRecord(Registration registration) {
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isPresent()) {
            return;
        }
        medicalRecordRepository.save(new MedicalRecord(
                registration.getPatient(),
                registration.getDoctor(),
                registration.getDepartment(),
                registration,
                "胸闷气短",
                "近 2 天胸闷气短",
                "无重大既往史",
                "生命体征平稳",
                "胸闷待查",
                "建议完善检验",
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
