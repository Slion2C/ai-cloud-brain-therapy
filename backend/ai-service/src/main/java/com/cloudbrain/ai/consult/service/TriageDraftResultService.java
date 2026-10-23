package com.cloudbrain.ai.consult.service;

import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.cloudbrain.triage.service.TriageDepartmentDoctorResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TriageDraftResultService {

    private static final int MAX_SUGGESTIONS = 6;
    private static final int MAX_SUGGESTION_LEN = 200;

    private final TriageResultRepository triageResultRepository;
    private final ObjectMapper objectMapper;

    public TriageDraftResultService(TriageResultRepository triageResultRepository,
                                    ObjectMapper objectMapper) {
        this.triageResultRepository = triageResultRepository;
        this.objectMapper = objectMapper;
    }

    public DraftResult persistDraft(TriageSession session,
                                    Patient patient,
                                    String symptomDescription,
                                    String duration,
                                    TriageDepartmentDoctorResolver.Resolution resolution,
                                    String riskLevel,
                                    String reason,
                                    List<String> suggestions,
                                    boolean modelUsed,
                                    boolean mockUsed,
                                    boolean ragUsed) {
        TriageResult draft = new TriageResult(
                session,
                patient,
                truncate(blankToDefault(symptomDescription, "（未提供症状描述）"), 1000),
                truncate(blankToDefault(duration, "见对话记录"), 100),
                null, null, null, null, null, null, null,
                resolution.department(),
                truncate(blankToDefault(riskLevel, "低风险"), 20),
                truncate(blankToDefault(reason, "由对话生成的初步分诊建议。"), 1000),
                suggestionsJson(suggestions),
                mockUsed,
                modelUsed,
                ragUsed
        );
        if (resolution.doctor() != null) {
            draft.recommendDoctor(resolution.doctor());
        }
        draft = triageResultRepository.save(draft);
        return new DraftResult(draft.getId(), resolution);
    }

    private String suggestionsJson(List<String> suggestions) {
        List<String> bounded = (suggestions == null ? List.<String>of() : suggestions).stream()
                .filter(s -> s != null && !s.isBlank())
                .limit(MAX_SUGGESTIONS)
                .map(s -> truncate(s, MAX_SUGGESTION_LEN))
                .toList();
        try {
            return objectMapper.writeValueAsString(bounded);
        } catch (JsonProcessingException exception) {
            return "[]";
        }
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    public record DraftResult(Long draftTriageId, TriageDepartmentDoctorResolver.Resolution resolution) {
    }
}
