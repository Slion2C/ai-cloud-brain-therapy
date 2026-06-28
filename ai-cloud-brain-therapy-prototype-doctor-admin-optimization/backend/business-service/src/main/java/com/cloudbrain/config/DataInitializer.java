package com.cloudbrain.config;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.ai.prompt.domain.AiPromptTemplate;
import com.cloudbrain.ai.prompt.repository.AiPromptTemplateRepository;
import com.cloudbrain.ai.rag.domain.RagKnowledge;
import com.cloudbrain.ai.rag.repository.RagKnowledgeRepository;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import com.cloudbrain.laborder.domain.LabItem;
import com.cloudbrain.laborder.repository.LabItemRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientHealthTrend;
import com.cloudbrain.patient.repository.PatientHealthTrendRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner initData(PatientRepository patientRepository,
                               PatientHealthTrendRepository healthTrendRepository,
                               DepartmentRepository departmentRepository,
                               DoctorRepository doctorRepository,
                               DoctorAccountRepository doctorAccountRepository,
                               AdminAccountRepository adminAccountRepository,
                               ExamItemRepository examItemRepository,
                               LabItemRepository labItemRepository,
                               PharmacyInventoryRepository pharmacyInventoryRepository,
                               RagKnowledgeRepository ragKnowledgeRepository,
                               AiPromptTemplateRepository aiPromptTemplateRepository,
                               PasswordEncoder passwordEncoder) {
        return args -> {
            Patient patient = patientRepository.findByUsername("patient001")
                    .orElseGet(() -> patientRepository.save(new Patient(
                            "patient001",
                            passwordEncoder.encode("123456"),
                            "\u738b\u5c0f\u660e",
                            "13812345678"
                    )));
            patient.updateProfile("\u738b\u5c0f\u660e", 22, "\u7537", "13812345678", "\u9752\u9709\u7d20\u8fc7\u654f", "\u65e0\u91cd\u5927\u65e2\u5f80\u53f2", "\u65e0");
            patientRepository.save(patient);
            initHealthTrends(healthTrendRepository, patient);

            Department cardiology = saveDepartmentIfAbsent(departmentRepository, "\u5fc3\u5185\u79d1", "Cardiology department.");
            Department respiratory = saveDepartmentIfAbsent(departmentRepository, "\u547c\u5438\u5185\u79d1", "Respiratory department.");
            Department gastro = saveDepartmentIfAbsent(departmentRepository, "\u6d88\u5316\u5185\u79d1", "Gastroenterology department.");
            Department neuro = saveDepartmentIfAbsent(departmentRepository, "\u795e\u7ecf\u5185\u79d1", "Neurology department.");
            Department general = saveDepartmentIfAbsent(departmentRepository, "\u5168\u79d1\u533b\u5b66\u79d1", "General medicine department.");

            saveDoctorIfAbsent(doctorRepository, cardiology, "\u674e\u533b\u751f", "\u4e3b\u4efb\u533b\u5e08", "Cardiovascular disease");
            Doctor respiratoryZhang = saveDoctorIfAbsent(doctorRepository, respiratory, "\u5f20\u533b\u751f", "\u526f\u4e3b\u4efb\u533b\u5e08", "Respiratory infection and asthma");
            saveDoctorIfAbsent(doctorRepository, gastro, "\u9648\u533b\u751f", "\u4e3b\u6cbb\u533b\u5e08", "Stomach pain and diarrhea");
            Doctor zhangMingyuan = saveDoctorIfAbsent(doctorRepository, neuro, "\u5f20\u660e\u8fdc", "\u4e3b\u4efb\u533b\u5e08", "Headache, dizziness, and cerebrovascular disease");
            saveDoctorIfAbsent(doctorRepository, neuro, "\u5218\u533b\u751f", "\u4e3b\u4efb\u533b\u5e08", "Headache and dizziness");
            saveDoctorIfAbsent(doctorRepository, general, "\u8d75\u533b\u751f", "\u4e3b\u6cbb\u533b\u5e08", "Common diseases");

            saveDoctorAccountIfAbsent(doctorAccountRepository, passwordEncoder, "doctor001", "\u5f20\u660e\u8fdc", "doctor", "\u95e8\u8bca\u533b\u751f", "\u795e\u7ecf\u5185\u79d1", "\u4e3b\u4efb\u533b\u5e08", zhangMingyuan);
            saveDoctorAccountIfAbsent(doctorAccountRepository, passwordEncoder, "doctor002", "\u5f20\u533b\u751f", "doctor", "\u95e8\u8bca\u533b\u751f", "\u547c\u5438\u5185\u79d1", "\u526f\u4e3b\u4efb\u533b\u5e08", respiratoryZhang);
            saveDoctorAccountIfAbsent(doctorAccountRepository, passwordEncoder, "exam001", "\u5468\u68c0\u67e5", "exam", "\u68c0\u67e5\u533b\u751f", "\u533b\u5b66\u5f71\u50cf\u79d1", "\u68c0\u67e5\u533b\u751f", null);
            saveDoctorAccountIfAbsent(doctorAccountRepository, passwordEncoder, "lab001", "\u6797\u68c0\u9a8c", "lab", "\u68c0\u9a8c\u533b\u751f", "\u68c0\u9a8c\u79d1", "\u4e3b\u7ba1\u6280\u5e08", null);
            saveDoctorAccountIfAbsent(doctorAccountRepository, passwordEncoder, "pharmacy001", "\u8d75\u836f\u5e08", "pharmacy", "\u836f\u623f\u7ba1\u7406\u5458", "\u836f\u623f", "\u836f\u5e08", null);

            saveAdminAccountIfAbsent(adminAccountRepository, passwordEncoder, "admin", "\u7cfb\u7edf\u7ba1\u7406\u5458", "admin", "\u8d85\u7ea7\u7ba1\u7406\u5458", "13800000001");
            saveAdminAccountIfAbsent(adminAccountRepository, passwordEncoder, "ops001", "\u8fd0\u8425\u7ba1\u7406\u5458", "ops", "\u8fd0\u8425\u7ba1\u7406\u5458", "13800000002");
            saveAdminAccountIfAbsent(adminAccountRepository, passwordEncoder, "audit001", "\u5ba1\u8ba1\u7ba1\u7406\u5458", "audit", "\u5ba1\u8ba1\u7ba1\u7406\u5458", "13800000003");

            initTriageKnowledge(ragKnowledgeRepository);
            initPromptTemplates(aiPromptTemplateRepository);
            initExamItems(examItemRepository);
            initLabItems(labItemRepository);
            initPharmacyInventory(pharmacyInventoryRepository);
        };
    }

    private void initHealthTrends(PatientHealthTrendRepository repository, Patient patient) {
        if (repository.existsByPatientId(patient.getId())) {
            return;
        }
        LocalDate today = LocalDate.now();
        repository.save(new PatientHealthTrend(patient, today.minusDays(6), "119/78", 75, new BigDecimal("5.5"), new BigDecimal("65.8"), "normal"));
        repository.save(new PatientHealthTrend(patient, today.minusDays(4), "120/80", 76, new BigDecimal("5.6"), new BigDecimal("65.5"), "stable"));
        repository.save(new PatientHealthTrend(patient, today.minusDays(2), "118/79", 74, new BigDecimal("5.4"), new BigDecimal("65.3"), "normal"));
    }

    private Department saveDepartmentIfAbsent(DepartmentRepository repository, String name, String description) {
        return repository.findByName(name).orElseGet(() -> repository.save(new Department(name, description)));
    }

    private Doctor saveDoctorIfAbsent(DoctorRepository repository, Department department, String name, String title, String specialty) {
        return repository.findByNameAndDepartmentName(name, department.getName())
                .orElseGet(() -> repository.save(new Doctor(department, name, title, specialty)));
    }

    private void saveDoctorAccountIfAbsent(DoctorAccountRepository repository, PasswordEncoder passwordEncoder, String username,
                                           String name, String roleId, String roleName, String departmentName, String title, Doctor linkedDoctor) {
        repository.findByUsername(username).orElseGet(() -> repository.save(new DoctorAccount(
                username, passwordEncoder.encode("123456"), name, roleId, roleName, departmentName, title, linkedDoctor
        )));
    }

    private void saveAdminAccountIfAbsent(AdminAccountRepository repository, PasswordEncoder passwordEncoder, String username,
                                          String name, String roleId, String roleName, String phone) {
        repository.findByUsername(username).orElseGet(() -> repository.save(new AdminAccount(
                username, passwordEncoder.encode("123456"), name, roleId, roleName, phone
        )));
    }

    private void initTriageKnowledge(RagKnowledgeRepository repository) {
        saveKnowledgeIfAbsent(repository, "\u80f8\u95f7", "[\"\u80f8\u75db\",\"\u6c14\u77ed\",\"\u5fc3\u60b8\"]", "Chest triage rule", "Chest discomfort may be related to cardiovascular disease.", "\u5fc3\u5185\u79d1", "\u4e2d\u98ce\u9669", 50);
        saveKnowledgeIfAbsent(repository, "\u53d1\u70ed", "[\"\u53d1\u70e7\",\"\u54b3\u55fd\",\"\u547c\u5438\u56f0\u96be\"]", "Fever triage rule", "Fever and cough may be related to respiratory disease.", "\u547c\u5438\u5185\u79d1", "\u4e2d\u98ce\u9669", 40);
        saveKnowledgeIfAbsent(repository, "\u8179\u75db", "[\"\u809a\u5b50\u75bc\",\"\u8179\u6cfb\",\"\u80c3\u75db\"]", "Abdominal pain triage rule", "Abdominal pain and diarrhea may be related to digestive disease.", "\u6d88\u5316\u5185\u79d1", "\u4f4e\u98ce\u9669", 30);
        saveKnowledgeIfAbsent(repository, "\u5934\u75db", "[\"\u5934\u6655\",\"\u9ebb\u6728\"]", "Headache triage rule", "Headache and dizziness may be related to neurological disease.", "\u795e\u7ecf\u5185\u79d1", "\u4e2d\u98ce\u9669", 30);
        saveKnowledgeIfAbsent(repository, "\u5e38\u89c1\u8f7b\u75c7", "[\"\u4e0d\u9002\",\"\u4e4f\u529b\"]", "General triage rule", "Unclear mild symptoms can be evaluated by general medicine.", "\u5168\u79d1\u533b\u5b66\u79d1", "\u4f4e\u98ce\u9669", 10);
    }

    private void saveKnowledgeIfAbsent(RagKnowledgeRepository repository, String primaryKeyword, String synonymsJson,
                                       String title, String content, String departmentName, String riskLevel, Integer priority) {
        repository.findFirstBySceneAndPrimaryKeywordOrderByPriorityDescIdAsc("TRIAGE", primaryKeyword)
                .orElseGet(() -> repository.save(new RagKnowledge("TRIAGE", primaryKeyword, synonymsJson, title, content, departmentName, riskLevel, priority)));
    }

    private void initPromptTemplates(AiPromptTemplateRepository repository) {
        savePromptIfAbsent(repository, "TRIAGE", "AI triage prompt", "You are a medical triage assistant. Return cautious auxiliary triage advice.");
        savePromptIfAbsent(repository, "MEDICAL_RECORD", "AI medical record prompt", "Generate a structured outpatient medical record draft for doctor confirmation.");
        savePromptIfAbsent(repository, "PRESCRIPTION_REVIEW", "AI prescription review prompt", "Review allergy, contraindication, interaction, and medication risk.");
        savePromptIfAbsent(repository, "CLINICAL_RESULT_INTERPRETATION", "Clinical result interpretation prompt", "Generate concise auxiliary interpretation for exam and lab results.");
        savePromptIfAbsent(repository, "HEALTH_ADVICE", "Health advice prompt", "Generate diet, lifestyle, exercise, medication, and follow-up advice.");
    }

    private void savePromptIfAbsent(AiPromptTemplateRepository repository, String scene, String name, String content) {
        if (!repository.existsByScene(scene)) {
            repository.save(new AiPromptTemplate(scene, name, content));
        }
    }

    private void initExamItems(ExamItemRepository repository) {
        saveExamItemIfAbsent(repository, "\u5fc3\u7535\u56fe", "\u5fc3\u529f\u80fd\u68c0\u67e5", "ECG exam.", "\u5fc3\u810f", new BigDecimal("35"));
        saveExamItemIfAbsent(repository, "\u80f8\u90e8 CT", "\u5f71\u50cf\u68c0\u67e5", "Chest CT exam.", "\u80f8\u90e8", new BigDecimal("260"));
        saveExamItemIfAbsent(repository, "\u8179\u90e8\u8d85\u58f0", "\u8d85\u58f0\u68c0\u67e5", "Abdominal ultrasound.", "\u8179\u90e8", new BigDecimal("120"));
        saveExamItemIfAbsent(repository, "\u5934\u9885 CT", "\u5f71\u50cf\u68c0\u67e5", "Head CT exam.", "\u5934\u90e8", new BigDecimal("240"));
    }

    private void saveExamItemIfAbsent(ExamItemRepository repository, String name, String category, String description, String bodyPart, BigDecimal price) {
        if (!repository.existsByName(name)) {
            repository.save(new ExamItem(name, category, description, bodyPart, price));
        }
    }

    private void initLabItems(LabItemRepository repository) {
        saveLabItemIfAbsent(repository, "\u8840\u5e38\u89c4", "\u4e34\u5e8a\u8840\u6db2\u68c0\u9a8c", "Blood routine test.", "\u9759\u8109\u8840", new BigDecimal("25"));
        saveLabItemIfAbsent(repository, "\u5c3f\u5e38\u89c4", "\u4f53\u6db2\u68c0\u9a8c", "Urine routine test.", "\u5c3f\u6db2", new BigDecimal("15"));
        saveLabItemIfAbsent(repository, "\u809d\u529f\u80fd", "\u751f\u5316\u68c0\u9a8c", "Liver function test.", "\u9759\u8109\u8840", new BigDecimal("80"));
        saveLabItemIfAbsent(repository, "\u80be\u529f\u80fd", "\u751f\u5316\u68c0\u9a8c", "Kidney function test.", "\u9759\u8109\u8840", new BigDecimal("70"));
        saveLabItemIfAbsent(repository, "\u8840\u7cd6", "\u751f\u5316\u68c0\u9a8c", "Blood glucose test.", "\u9759\u8109\u8840", new BigDecimal("20"));
    }

    private void saveLabItemIfAbsent(LabItemRepository repository, String name, String category, String description, String sampleType, BigDecimal price) {
        if (!repository.existsByName(name)) {
            repository.save(new LabItem(name, category, description, sampleType, price));
        }
    }

    private void initPharmacyInventory(PharmacyInventoryRepository repository) {
        saveInventoryIfAbsent(repository, "\u963f\u53f8\u5339\u6797\u80a0\u6eb6\u7247", "100mg*30", 200, 30);
        saveInventoryIfAbsent(repository, "\u785d\u82ef\u5730\u5e73\u63a7\u91ca\u7247", "30mg*7", 120, 20);
        saveInventoryIfAbsent(repository, "\u963f\u83ab\u897f\u6797\u80f6\u56ca", "0.25g*24", 100, 20);
        saveInventoryIfAbsent(repository, "\u5e03\u6d1b\u82ac\u7f13\u91ca\u80f6\u56ca", "300mg*20", 150, 30);
        saveInventoryIfAbsent(repository, "\u8f85\u9176 Q10 \u80f6\u56ca", "10mg*30", 80, 20);
    }

    private void saveInventoryIfAbsent(PharmacyInventoryRepository repository, String drugName, String specification, Integer stockQuantity, Integer warningThreshold) {
        if (!repository.existsByDrugNameAndSpecification(drugName, specification)) {
            repository.save(new PharmacyInventory(drugName, specification, stockQuantity, warningThreshold));
        }
    }
}
