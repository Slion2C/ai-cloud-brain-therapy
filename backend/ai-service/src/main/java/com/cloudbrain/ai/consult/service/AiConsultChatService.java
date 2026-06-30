package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageMessage;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageMessageRepository;
import com.cloudbrain.triage.repository.TriageSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AiConsultChatService {

    private final TriageSessionRepository triageSessionRepository;
    private final TriageMessageRepository triageMessageRepository;
    private final TriageQuestionFlowService questionFlowService;
    private final TriageDraftResultService draftResultService;

    public AiConsultChatService(TriageSessionRepository triageSessionRepository,
                                TriageMessageRepository triageMessageRepository,
                                TriageQuestionFlowService questionFlowService,
                                TriageDraftResultService draftResultService) {
        this.triageSessionRepository = triageSessionRepository;
        this.triageMessageRepository = triageMessageRepository;
        this.questionFlowService = questionFlowService;
        this.draftResultService = draftResultService;
    }

    @Transactional
    public AiConsultChatResponse chat(Patient patient, AiConsultChatRequest request) {
        TriageSession session = findOrCreateSession(patient, request.sessionId());
        List<TriageMessage> beforeMessages = triageMessageRepository.findBySessionOrderByCreatedAtAscIdAsc(session);
        String answeringQuestionKey = questionFlowService.firstMissingQuestionKey(beforeMessages);
        if (answeringQuestionKey == null) {
            throw new BusinessException(400, "当前问诊会话已完成，请发起新的问诊");
        }
        triageMessageRepository.save(new TriageMessage(
                session,
                patient,
                "PATIENT",
                answeringQuestionKey,
                request.message().trim()
        ));
        session.touch();

        List<TriageMessage> currentMessages = triageMessageRepository.findBySessionOrderByCreatedAtAscIdAsc(session);
        TriageQuestionFlowService.NextQuestionResult flowResult = questionFlowService.collect(currentMessages);
        if (!flowResult.completed()) {
            saveAiReply(session, patient, flowResult.questionKey(), flowResult.reply());
            triageSessionRepository.save(session);
            return new AiConsultChatResponse(
                    session.getSessionId(),
                    flowResult.reply(),
                    flowResult.questionKey(),
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    flowResult.collectedInfo(),
                    null,
                    null,
                    null,
                    null
            );
        }

        TriageDraftResultService.DraftResult draftResult = draftResultService.createDraft(
                session,
                patient,
                flowResult.completedInfo()
        );
        session.markDraftReady();
        triageSessionRepository.save(session);
        saveAiReply(session, patient, null, draftResult.reply());
        return new AiConsultChatResponse(
                session.getSessionId(),
                draftResult.reply(),
                null,
                true,
                draftResult.draftTriageId(),
                departmentId(draftResult.department()),
                departmentName(draftResult.department()),
                doctorId(draftResult.doctor()),
                doctorName(draftResult.doctor()),
                flowResult.collectedInfo(),
                draftResult.riskLevel(),
                draftResult.evidence(),
                draftResult.modelUsed(),
                draftResult.mockUsed()
        );
    }

    private TriageSession findOrCreateSession(Patient patient, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return triageSessionRepository.save(new TriageSession("triage-" + UUID.randomUUID(), patient));
        }
        // 前端生成的 sessionId 可能尚未持久化，查不到时创建新会话
        TriageSession session = triageSessionRepository.findBySessionId(sessionId.trim())
                .orElse(null);
        if (session == null) {
            return triageSessionRepository.save(new TriageSession(sessionId.trim(), patient));
        }
        if (!session.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该问诊会话");
        }
        if (!"ACTIVE".equals(session.getStatus())) {
            throw new BusinessException(400, "当前问诊会话已完成，请发起新的问诊");
        }
        return session;
    }

    private void saveAiReply(TriageSession session, Patient patient, String questionKey, String reply) {
        triageMessageRepository.save(new TriageMessage(session, patient, "AI", questionKey, reply));
    }

    private Long departmentId(Department department) {
        return department == null ? null : department.getId();
    }

    private String departmentName(Department department) {
        return department == null ? null : department.getName();
    }

    private Long doctorId(Doctor doctor) {
        return doctor == null ? null : doctor.getId();
    }

    private String doctorName(Doctor doctor) {
        return doctor == null ? null : doctor.getName();
    }
}
