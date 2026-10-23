package com.cloudbrain.admin;

import com.cloudbrain.admin.dto.AdminLoginRequest;
import com.cloudbrain.admin.dto.AdminLoginResponse;
import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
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
class AdminAuthManagementControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DoctorRepository doctorRepository;

    @Test
    void allDemoAdminAccountsCanLogin() throws Exception {
        assertAdminLogin("admin", "admin");
        assertAdminLogin("ops001", "ops");
        assertAdminLogin("audit001", "audit");
    }

    @Test
    void adminTokenCanAccessAdminManagementEndpoints() throws Exception {
        String token = loginAdmin("admin");

        mockMvc.perform(get("/api/admin/users/patients")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/admin/ai-config")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rag").exists());
    }

    @Test
    void adminCanMaintainPatientAccounts() throws Exception {
        String token = loginAdmin("admin");
        String username = "admin_patient_" + System.currentTimeMillis();

        String createBody = """
                {
                  "username": "%s",
                  "password": "123456",
                  "name": "测试患者",
                  "phone": "13900001111",
                  "age": 31,
                  "gender": "男",
                  "allergyHistory": "无",
                  "pastHistory": "无重大既往史",
                  "currentMedication": "无"
                }
                """.formatted(username);
        String createResponse = mockMvc.perform(post("/api/admin/patient/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.name").value("测试患者"))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long patientId = objectMapper.readTree(createResponse).path("data").path("patientId").asLong();

        String updateBody = """
                {
                  "patientId": %d,
                  "username": "%s",
                  "name": "测试患者已编辑",
                  "phone": "13900002222",
                  "age": 32,
                  "gender": "女",
                  "allergyHistory": "青霉素过敏",
                  "pastHistory": "无重大既往史",
                  "currentMedication": "无"
                }
                """.formatted(patientId, username);
        mockMvc.perform(post("/api/admin/patient/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试患者已编辑"))
                .andExpect(jsonPath("$.data.phone").value("13900002222"));

        String statusBody = """
                {
                  "patientId": %d,
                  "enabled": false
                }
                """.formatted(patientId);
        mockMvc.perform(post("/api/admin/patient/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
    }
    @Test
    void adminCanMaintainDrugBasicInformation() throws Exception {
        String token = loginAdmin("admin");

        mockMvc.perform(get("/api/admin/drugs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(1)));

        String drugName = "test-drug-" + System.currentTimeMillis();
        String createBody = """
                {
                  "drugName": "%s",
                  "specification": "10mg*12",
                  "stockQuantity": 30,
                  "warningThreshold": 5
                }
                """.formatted(drugName);
        String createResponse = mockMvc.perform(post("/api/admin/drug/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.drugName").value(drugName))
                .andExpect(jsonPath("$.data.stockQuantity").value(30))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long drugId = objectMapper.readTree(createResponse).path("data").path("drugId").asLong();

        String updateBody = """
                {
                  "drugId": %d,
                  "drugName": "%s",
                  "specification": "10mg*12",
                  "stockQuantity": 45,
                  "warningThreshold": 8
                }
                """.formatted(drugId, drugName);
        mockMvc.perform(post("/api/admin/drug/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stockQuantity").value(45))
                .andExpect(jsonPath("$.data.warningThreshold").value(8));

        String statusBody = """
                {
                  "drugId": %d,
                  "enabled": false
                }
                """.formatted(drugId);
        mockMvc.perform(post("/api/admin/drug/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    @Test
    void adminCanSaveAiProviderConfig() throws Exception {
        String token = loginAdmin("admin");
        String model = "test-model-" + System.currentTimeMillis();
        String embeddingModel = "test-embedding-" + System.currentTimeMillis();

        String body = """
                {
                  "rag": {
                    "enabled": true,
                    "syncOnStartup": false,
                    "topK": 5
                  },
                  "llm": {
                    "enabled": true,
                    "baseUrl": "https://api.example.com/v1",
                    "apiKey": "sk-test-admin-config-123456",
                    "model": "%s",
                    "timeoutSeconds": 30
                  },
                  "embedding": {
                    "baseUrl": "https://embedding.example.com/v1",
                    "apiKey": "sk-embed-admin-config-123456",
                    "model": "%s",
                    "timeoutSeconds": 25
                  },
                  "chroma": {
                    "baseUrl": "http://localhost:18000",
                    "collectionName": "test_collection"
                  }
                }
                """.formatted(model, embeddingModel);

        mockMvc.perform(post("/api/admin/ai-config/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rag.topK").value(5))
                .andExpect(jsonPath("$.data.rag.syncOnStartup").value(false))
                .andExpect(jsonPath("$.data.llm.model").value(model))
                .andExpect(jsonPath("$.data.llm.apiKeyMasked").value("sk-t****3456"))
                .andExpect(jsonPath("$.data.embedding.model").value(embeddingModel))
                .andExpect(jsonPath("$.data.embedding.apiKeyMasked").value("sk-e****3456"))
                .andExpect(jsonPath("$.data.chroma.collectionName").value("test_collection"))
                .andExpect(jsonPath("$.data.llmPersisted").value(true))
                .andExpect(jsonPath("$.data.embeddingPersisted").value(true));

        mockMvc.perform(get("/api/admin/ai-config")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.llm.model").value(model))
                .andExpect(jsonPath("$.data.embedding.model").value(embeddingModel))
                .andExpect(jsonPath("$.data.chroma.collectionName").value("test_collection"));
    }
    @Test
    void adminCanMaintainDoctorSchedules() throws Exception {
        String token = loginAdmin("admin");
        long doctorId = doctorRepository.findAll().stream()
                .findFirst()
                .orElseThrow()
                .getId();
        LocalDate scheduleDate = LocalDate.now().plusDays(2000 + System.currentTimeMillis() % 1000);
        String timeSlot = "test-slot-" + System.currentTimeMillis();

        String createBody = """
                {
                  "doctorId": %d,
                  "scheduleDate": "%s",
                  "timeSlot": "%s",
                  "totalQuota": 20,
                  "leftQuota": 20,
                  "enabled": true
                }
                """.formatted(doctorId, scheduleDate, timeSlot);
        String createResponse = mockMvc.perform(post("/api/admin/schedule/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.doctorId").value(doctorId))
                .andExpect(jsonPath("$.data.totalQuota").value(20))
                .andExpect(jsonPath("$.data.leftQuota").value(20))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long scheduleId = objectMapper.readTree(createResponse).path("data").path("scheduleId").asLong();

        String updateBody = """
                {
                  "scheduleId": %d,
                  "doctorId": %d,
                  "scheduleDate": "%s",
                  "timeSlot": "%s",
                  "totalQuota": 25,
                  "leftQuota": 18,
                  "enabled": true
                }
                """.formatted(scheduleId, doctorId, scheduleDate, timeSlot);
        mockMvc.perform(post("/api/admin/schedule/save")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalQuota").value(25))
                .andExpect(jsonPath("$.data.leftQuota").value(18));

        String statusBody = """
                {
                  "scheduleId": %d,
                  "enabled": false
                }
                """.formatted(scheduleId);
        mockMvc.perform(post("/api/admin/schedule/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(get("/api/admin/schedules")
                        .param("doctorId", String.valueOf(doctorId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(1)));

        LocalDate generateStart = scheduleDate.plusDays(10);
        String generateBody = """
                {
                  "doctorId": %d,
                  "startDate": "%s",
                  "days": 2,
                  "totalQuota": 12,
                  "timeSlots": ["09:00-10:00"]
                }
                """.formatted(doctorId, generateStart);
        mockMvc.perform(post("/api/admin/schedule/ai-generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(2)));
    }
    @Test
    void adminEndpointsRejectMissingPatientAndDoctorTokens() throws Exception {
        mockMvc.perform(get("/api/admin/users/patients"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        mockMvc.perform(get("/api/admin/users/patients")
                        .header("Authorization", "Bearer " + loginPatient()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/admin/users/patients")
                        .header("Authorization", "Bearer " + loginDoctor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private void assertAdminLogin(String username, String roleId) throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest(username, "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.admin.username").value(username))
                .andExpect(jsonPath("$.data.admin.roleId").value(roleId));
    }

    private String loginAdmin(String username) throws Exception {
        String response = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest(username, "123456"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Result<AdminLoginResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data().token();
    }

    private String loginDoctor() throws Exception {
        String response = mockMvc.perform(post("/api/doctor/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DoctorLoginRequest("doctor001", "123456"))))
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
                "patient001", "123456", "123456", captcha, false, "admin-test-device"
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
