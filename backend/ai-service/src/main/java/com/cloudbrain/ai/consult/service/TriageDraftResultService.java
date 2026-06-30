package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.CollectedTriageInfo;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.llm.service.TriageAiService;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.service.RagKnowledgeService;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.service.DoctorRecommendationService;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TriageDraftResultService {

    private final RagKnowledgeService ragKnowledgeService;
    private final TriageAiService triageAiService;
    private final RegistrationInternalClient registrationInternalClient;
    private final DoctorRecommendationService doctorRecommendationService;
    private final TriageResultRepository triageResultRepository;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;

    public TriageDraftResultService(RagKnowledgeService ragKnowledgeService,
                                    TriageAiService triageAiService,
                                    RegistrationInternalClient registrationInternalClient,
                                    DoctorRecommendationService doctorRecommendationService,
                                    TriageResultRepository triageResultRepository,
                                    ObjectMapper objectMapper,
                                    EntityManager entityManager) {
        this.ragKnowledgeService = ragKnowledgeService;
        this.triageAiService = triageAiService;
        this.registrationInternalClient = registrationInternalClient;
        this.doctorRecommendationService = doctorRecommendationService;
        this.triageResultRepository = triageResultRepository;
        this.objectMapper = objectMapper;
        this.entityManager = entityManager;
    }

    public DraftResult createDraft(TriageSession session, Patient patient, CollectedTriageInfo info) {
        List<RagKnowledgeHit> ragHits = ragKnowledgeService.search(new TriageRagSearchRequest(
                info.symptomDescription(),
                info.duration(),
                info.fever(),
                info.painLevel(),
                info.pastHistory(),
                info.allergyHistory(),
                info.currentMedication()
        ));
        TriageAiResult aiResult = triageAiService.analyze(new TriageAiRequest(
                info.symptomDescription(),
                info.duration(),
                info.age(),
                info.gender(),
                info.pastHistory(),
                info.allergyHistory(),
                info.currentMedication(),
                info.fever(),
                info.painLevel(),
                ragHits
        ));
        Department department = resolveDepartment(aiResult.departmentName());
        Doctor doctor = doctorRecommendationService.recommend(department);
        TriageResult draft = new TriageResult(
                session,
                patient,
                info.symptomDescription(),
                info.duration(),
                info.age(),
                info.gender(),
                info.pastHistory(),
                info.allergyHistory(),
                info.currentMedication(),
                info.fever(),
                info.painLevel(),
                department,
                aiResult.riskLevel(),
                aiResult.reason(),
                suggestionsJson(aiResult.suggestions()),
                !aiResult.modelUsed(),
                aiResult.modelUsed(),
                !ragHits.isEmpty()
        );
        draft.recommendDoctor(doctor);
        draft = triageResultRepository.save(draft);
        return new DraftResult(draft.getId(), buildReply(aiResult), department, doctor,
                aiResult.riskLevel(), aiResult.reason(), aiResult.modelUsed(), !aiResult.modelUsed());
    }

    private Department resolveDepartment(String departmentName) {
        if (departmentName == null || departmentName.isBlank()) {
            return null;
        }
        var department = registrationInternalClient.departmentByName(departmentName);
        return department == null || department.departmentId() == null
                ? null
                : entityManager.getReference(Department.class, department.departmentId());
    }

    private String buildReply(TriageAiResult aiResult) {
        return "已完成问诊信息采集，并生成初步分诊草稿。推荐科室："
                + aiResult.departmentName()
                + "；风险等级："
                + aiResult.riskLevel()
                + "。"
                + aiResult.reason();
    }

    private String suggestionsJson(List<String> suggestions) {
        try {
            return objectMapper.writeValueAsString(suggestions == null ? List.of() : suggestions);
        } catch (JsonProcessingException exception) {
            return "[]";
        }
    }

    public record DraftResult(Long draftTriageId, String reply, Department department, Doctor doctor,
                               String riskLevel, String evidence, boolean modelUsed, boolean mockUsed) {
    }
}
