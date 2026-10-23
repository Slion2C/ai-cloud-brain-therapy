package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.CollectedTriageInfo;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.llm.service.TriageAiService;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.service.RagKnowledgeService;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TriageDraftResultService {

    private final RagKnowledgeService ragKnowledgeService;
    private final TriageAiService triageAiService;
    private final DepartmentRepository departmentRepository;
    private final TriageResultRepository triageResultRepository;
    private final ObjectMapper objectMapper;

    public TriageDraftResultService(RagKnowledgeService ragKnowledgeService,
                                    TriageAiService triageAiService,
                                    DepartmentRepository departmentRepository,
                                    TriageResultRepository triageResultRepository,
                                    ObjectMapper objectMapper) {
        this.ragKnowledgeService = ragKnowledgeService;
        this.triageAiService = triageAiService;
        this.departmentRepository = departmentRepository;
        this.triageResultRepository = triageResultRepository;
        this.objectMapper = objectMapper;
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
        Department department = departmentRepository.findByName(aiResult.departmentName()).orElse(null);
        TriageResult draft = triageResultRepository.save(new TriageResult(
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
        ));
        return new DraftResult(draft.getId(), buildReply(aiResult));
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

    public record DraftResult(Long draftTriageId, String reply) {
    }
}
