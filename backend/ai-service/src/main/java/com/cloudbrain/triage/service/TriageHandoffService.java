package com.cloudbrain.triage.service;

import com.cloudbrain.common.triage.TriageContracts.Handoff;
import com.cloudbrain.common.triage.TriageContracts.Ref;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.repository.TriageResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Internal read of confirmed triage results for registration and the outpatient doctor. A result is returned only
 * when it belongs to the patient the caller names, so a wrong or forged triage id never shows another patient's data.
 */
@Service
public class TriageHandoffService {
    /** Prefix written by the code-side red-flag path (AiConsultChatService.finalizeRedFlag). */
    static final String RED_FLAG_PREFIX = "规则命中紧急警示信号";
    private static final int MAX_REFS = 200;

    private final TriageResultRepository results;

    public TriageHandoffService(TriageResultRepository results) {
        this.results = results;
    }

    @Transactional(readOnly = true)
    public List<Handoff> handoffs(List<Ref> refs) {
        if (refs == null || refs.isEmpty()) return List.of();
        Map<Long, Long> expected = new LinkedHashMap<>();
        for (Ref r : refs.subList(0, Math.min(refs.size(), MAX_REFS))) {
            if (r != null && r.triageId() != null && r.patientId() != null) expected.put(r.triageId(), r.patientId());
        }
        List<Handoff> out = new ArrayList<>();
        for (TriageResult t : results.findAllById(expected.keySet())) {
            if (t.getPatient() == null || !Objects.equals(t.getPatient().getId(), expected.get(t.getId()))) continue;
            out.add(of(t));
        }
        return out;
    }

    static Handoff of(TriageResult t) {
        String reason = t.getReason();
        return new Handoff(t.getId(), t.getPatient().getId(), t.getStatus(), t.getSymptomDescription(), t.getDuration(),
                t.getRiskLevel(), t.getRecommendedDepartment() == null ? null : t.getRecommendedDepartment().getName(),
                reason, reason != null && reason.startsWith(RED_FLAG_PREFIX), Boolean.TRUE.equals(t.getModelUsed()), t.getCreatedAt());
    }
}
