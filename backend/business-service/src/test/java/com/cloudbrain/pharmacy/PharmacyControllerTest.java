package com.cloudbrain.pharmacy;

import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.pharmacy.repository.PharmacyTransactionRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
class PharmacyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PatientRepository patientRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private PrescriptionRepository prescriptionRepository;

    @Autowired
    private PharmacyInventoryRepository inventoryRepository;

    @Autowired
    private PharmacyTransactionRepository transactionRepository;

    @Test
    void pharmacyDispenseReturnAndInventoryUseDatabase() throws Exception {
        String pharmacyToken = loginDoctor("pharmacy001");
        Prescription prescription = pendingPrescription();
        PharmacyInventory inventory = ensureInventory("测试药品A", "10mg*10片", 20);

        List<PharmacyPrescriptionResponse> pending = listDispense(pharmacyToken);
        assertThat(pending).anyMatch(item -> item.prescriptionId().equals(prescription.getId()));

        PharmacyPrescriptionResponse dispensed = confirmDispense(pharmacyToken, prescription.getId());
        assertThat(dispensed.status()).isEqualTo("DISPENSED");

        PharmacyInventory afterDispense = inventoryRepository.findById(inventory.getId()).orElseThrow();
        assertThat(afterDispense.getStockQuantity()).isEqualTo(18);
        assertThat(transactionRepository.findTop100ByTransactionTypeOrderByCreatedAtDesc("DISPENSE"))
                .anyMatch(transaction -> transaction.getPrescription().getId().equals(prescription.getId()));

        PharmacyPrescriptionResponse returned = confirmReturn(pharmacyToken, prescription.getId());
        assertThat(returned.status()).isEqualTo("RETURNED");

        PharmacyInventory afterReturn = inventoryRepository.findById(inventory.getId()).orElseThrow();
        assertThat(afterReturn.getStockQuantity()).isEqualTo(20);
        assertThat(transactionRepository.findTop100ByTransactionTypeOrderByCreatedAtDesc("RETURN"))
                .anyMatch(transaction -> transaction.getPrescription().getId().equals(prescription.getId()));

        List<PharmacyInventoryResponse> inventories = inventory(pharmacyToken);
        assertThat(inventories).anyMatch(item -> item.inventoryId().equals(inventory.getId()));

        List<PharmacyTransactionResponse> transactions = transactions(pharmacyToken, "ALL");
        assertThat(transactions).anyMatch(item -> item.prescriptionId().equals(prescription.getId()));
    }

    @Test
    void pharmacyEndpointsRejectNonPharmacyRole() throws Exception {
        String doctorToken = loginDoctor("doctor001");
        mockMvc.perform(get("/api/pharmacy/dispense/list")
                        .header("Authorization", bearer(doctorToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(403));
    }

    private List<PharmacyPrescriptionResponse> listDispense(String token) throws Exception {
        String response = mockMvc.perform(get("/api/pharmacy/dispense/list")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<PharmacyPrescriptionResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private PharmacyPrescriptionResponse confirmDispense(String token, Long prescriptionId) throws Exception {
        String response = mockMvc.perform(post("/api/pharmacy/dispense/confirm")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PharmacyConfirmRequest(prescriptionId, null))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<PharmacyPrescriptionResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private PharmacyPrescriptionResponse confirmReturn(String token, Long prescriptionId) throws Exception {
        String response = mockMvc.perform(post("/api/pharmacy/return/confirm")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PharmacyConfirmRequest(prescriptionId, "测试退药"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<PharmacyPrescriptionResponse> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private List<PharmacyInventoryResponse> inventory(String token) throws Exception {
        String response = mockMvc.perform(get("/api/pharmacy/inventory/list")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<PharmacyInventoryResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private List<PharmacyTransactionResponse> transactions(String token, String type) throws Exception {
        String response = mockMvc.perform(get("/api/pharmacy/transaction/list")
                        .header("Authorization", bearer(token))
                        .param("type", type))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Result<List<PharmacyTransactionResponse>> result = objectMapper.readValue(response, new TypeReference<>() {
        });
        return result.data();
    }

    private Prescription pendingPrescription() {
        Patient patient = patientRepository.findByUsername("patient001").orElseThrow();
        Department department = departmentRepository.findByName("心内科").orElseThrow();
        Doctor doctor = doctorRepository.findByNameAndDepartmentName("李医生", "心内科").orElseThrow();
        Prescription prescription = new Prescription(
                patient,
                doctor,
                department,
                null,
                "RXTEST" + System.nanoTime(),
                "测试诊断",
                "低风险",
                "审核通过",
                "测试处方",
                "PENDING_DISPENSE",
                LocalDateTime.now()
        );
        prescription.addItem(new PrescriptionItem(
                "测试药品A",
                "10mg*10片",
                "10mg",
                "每日一次",
                "口服",
                "2 盒",
                "饭后服用"
        ));
        return prescriptionRepository.save(prescription);
    }

    private PharmacyInventory ensureInventory(String drugName, String specification, int stockQuantity) {
        PharmacyInventory inventory = inventoryRepository
                .findByDrugNameAndSpecification(drugName, specification)
                .orElseGet(() -> new PharmacyInventory(drugName, specification, stockQuantity, 5));
        inventory.setStockQuantity(stockQuantity);
        return inventoryRepository.save(inventory);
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
