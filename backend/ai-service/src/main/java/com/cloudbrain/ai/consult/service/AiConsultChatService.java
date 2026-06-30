package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.ai.consult.dto.ConversationalTriageResult;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.service.MockTriageAiService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.service.RagKnowledgeService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DepartmentSummary;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageMessage;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageMessageRepository;
import com.cloudbrain.triage.repository.TriageSessionRepository;
import com.cloudbrain.triage.service.TriageDepartmentDoctorResolver;
import com.cloudbrain.triage.service.TriageDepartmentDoctorResolver.Resolution;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AiConsultChatService {

    private static final int CANNED_THRESHOLD = 3;
    private static final int MAX_PATIENT_TURNS = 12;
    private static final String DEFAULT_DURATION = "见对话记录";

    private static final List<String> CANNED_FOLLOWUPS = List.of(
            "能否再详细描述一下您的不适？",
            "这种情况已经持续多久了？",
            "症状有没有伴随发热、恶心或其他不适？"
    );

    private final TriageSessionRepository sessionRepository;
    private final TriageMessageRepository messageRepository;
    private final TriageDraftResultService draftResultService;
    private final RagKnowledgeService ragKnowledgeService;
    private final TriageDepartmentDoctorResolver departmentDoctorResolver;
    private final ConversationalTriagePromptBuilder promptBuilder;
    private final ConversationalTriageResponseParser responseParser;
    private final LlmClientService llmClientService;
    private final MockTriageAiService mockTriageAiService;
    private final AiCallLogService aiCallLogService;

    public AiConsultChatService(TriageSessionRepository sessionRepository,
                                TriageMessageRepository messageRepository,
                                TriageDraftResultService draftResultService,
                                RagKnowledgeService ragKnowledgeService,
                                TriageDepartmentDoctorResolver departmentDoctorResolver,
                                ConversationalTriagePromptBuilder promptBuilder,
                                ConversationalTriageResponseParser responseParser,
                                LlmClientService llmClientService,
                                MockTriageAiService mockTriageAiService,
                                AiCallLogService aiCallLogService) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.draftResultService = draftResultService;
        this.ragKnowledgeService = ragKnowledgeService;
        this.departmentDoctorResolver = departmentDoctorResolver;
        this.promptBuilder = promptBuilder;
        this.responseParser = responseParser;
        this.llmClientService = llmClientService;
        this.mockTriageAiService = mockTriageAiService;
        this.aiCallLogService = aiCallLogService;
    }

    @Transactional
    public AiConsultChatResponse chat(Patient patient, AiConsultChatRequest request) {
        TriageSession session = findOrCreateSession(patient, request.sessionId());
        messageRepository.save(new TriageMessage(session, patient, "PATIENT", null, request.message().trim()));
        session.touch();

        List<TriageMessage> history = messageRepository.findBySessionOrderByCreatedAtAscIdAsc(session);
        int patientTurns = (int) history.stream().filter(m -> "PATIENT".equals(m.getRole())).count();
        String symptomCorpus = patientCorpus(history);
        List<RagKnowledgeHit> ragHits = ragSafely(symptomCorpus);
        boolean ragHit = !ragHits.isEmpty();
        List<DepartmentSummary> departments = departmentDoctorResolver.fetchEnabledDepartments();
        List<String> whitelistNames = departments.stream().map(DepartmentSummary::name).toList();

        long startedAt = System.currentTimeMillis();
        String prompt = promptBuilder.build(history, ragHits, whitelistNames);
        ConversationalTriageResult parsed = responseParser.parse(llmClientService.chat(prompt));

        if (parsed.success()) {
            logResult(startedAt, parsed, ragHit);
            if (parsed.ready()) {
                return finalizeAndRespond(session, patient, parsed, ragHits, ragHit, symptomCorpus, departments);
            }
            if (patientTurns >= MAX_PATIENT_TURNS) {
                return finalizeViaMock(session, patient, ragHits, ragHit, symptomCorpus, departments);
            }
            return continueAndRespond(session, patient, parsed, ragHit);
        }
        return degrade(session, patient, parsed, patientTurns, ragHit, ragHits, symptomCorpus, departments, startedAt);
    }

    private AiConsultChatResponse continueAndRespond(TriageSession session,
                                                     Patient patient,
                                                     ConversationalTriageResult parsed,
                                                     boolean ragHit) {
        String reply = parsed.reply() == null || parsed.reply().isBlank()
                ? "可以再补充一些细节吗？"
                : parsed.reply();
        saveAiMessage(session, patient, reply);
        sessionRepository.save(session);
        return new AiConsultChatResponse(
                session.getSessionId(),
                reply,
                false,
                null, null, null, null, null,
                null, null,
                parsed.modelUsed(),
                !parsed.modelUsed(),
                ragHit
        );
    }

    private AiConsultChatResponse finalizeAndRespond(TriageSession session,
                                                     Patient patient,
                                                     ConversationalTriageResult parsed,
                                                     List<RagKnowledgeHit> ragHits,
                                                     boolean ragHit,
                                                     String symptomCorpus,
                                                     List<DepartmentSummary> departments) {
        Resolution resolution = departmentDoctorResolver.resolve(parsed.departmentName(), departments, ragHits);
        TriageDraftResultService.DraftResult draft = draftResultService.persistDraft(
                session,
                patient,
                symptomCorpus,
                DEFAULT_DURATION,
                resolution,
                parsed.riskLevel(),
                parsed.reason(),
                parsed.suggestions(),
                parsed.modelUsed(),
                !parsed.modelUsed(),
                ragHit
        );
        session.markDraftReady();
        sessionRepository.save(session);
        String reply = parsed.reply() == null || parsed.reply().isBlank()
                ? "已为您完成初步分诊，请查看推荐结果。"
                : parsed.reply();
        saveAiMessage(session, patient, reply);
        return new AiConsultChatResponse(
                session.getSessionId(),
                reply,
                true,
                draft.draftTriageId(),
                resolution.departmentId(),
                resolution.departmentName(),
                resolution.doctorId(),
                resolution.doctorName(),
                parsed.riskLevel(),
                parsed.reason(),
                parsed.modelUsed(),
                !parsed.modelUsed(),
                ragHit
        );
    }

    private AiConsultChatResponse degrade(TriageSession session,
                                          Patient patient,
                                          ConversationalTriageResult failed,
                                          int patientTurns,
                                          boolean ragHit,
                                          List<RagKnowledgeHit> ragHits,
                                          String symptomCorpus,
                                          List<DepartmentSummary> departments,
                                          long startedAt) {
        logResult(startedAt, failed, ragHit);
        if (patientTurns < CANNED_THRESHOLD) {
            int idx = Math.min(Math.max(patientTurns - 1, 0), CANNED_FOLLOWUPS.size() - 1);
            String reply = CANNED_FOLLOWUPS.get(idx);
            saveAiMessage(session, patient, reply);
            sessionRepository.save(session);
            return new AiConsultChatResponse(
                    session.getSessionId(),
                    reply,
                    false,
                    null, null, null, null, null,
                    null, null,
                    false, true, ragHit
            );
        }
        return finalizeViaMock(session, patient, ragHits, ragHit, symptomCorpus, departments);
    }

    private AiConsultChatResponse finalizeViaMock(TriageSession session,
                                                  Patient patient,
                                                  List<RagKnowledgeHit> ragHits,
                                                  boolean ragHit,
                                                  String symptomCorpus,
                                                  List<DepartmentSummary> departments) {
        TriageAiRequest mockInput = new TriageAiRequest(
                symptomCorpus, DEFAULT_DURATION,
                null, null, null, null, null, null, null,
                ragHits
        );
        TriageAiResult mock = mockTriageAiService.analyze(mockInput, null);
        Resolution resolution = departmentDoctorResolver.resolve(mock.departmentName(), departments, ragHits);
        TriageDraftResultService.DraftResult draft = draftResultService.persistDraft(
                session, patient, symptomCorpus, DEFAULT_DURATION,
                resolution,
                mock.riskLevel(),
                mock.reason(),
                mock.suggestions(),
                false, true, ragHit
        );
        session.markDraftReady();
        sessionRepository.save(session);
        String deptForReply = resolution.departmentName() == null
                ? (mock.departmentName() == null ? "全科医学科" : mock.departmentName())
                : resolution.departmentName();
        String reply = "已根据本地知识库为您生成初步分诊建议。推荐科室：" + deptForReply
                + "；风险等级：" + mock.riskLevel() + "。" + mock.reason();
        saveAiMessage(session, patient, reply);
        return new AiConsultChatResponse(
                session.getSessionId(), reply, true,
                draft.draftTriageId(),
                resolution.departmentId(),
                resolution.departmentName(),
                resolution.doctorId(),
                resolution.doctorName(),
                mock.riskLevel(), mock.reason(),
                false, true, ragHit
        );
    }

    private TriageSession findOrCreateSession(Patient patient, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return sessionRepository.save(new TriageSession("triage-" + UUID.randomUUID(), patient));
        }
        TriageSession session = sessionRepository.findBySessionId(sessionId.trim()).orElse(null);
        if (session == null) {
            return sessionRepository.save(new TriageSession(sessionId.trim(), patient));
        }
        if (!session.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该问诊会话");
        }
        if (!"ACTIVE".equals(session.getStatus())) {
            throw new BusinessException(400, "当前问诊会话已完成，请发起新的问诊");
        }
        return session;
    }

    private void saveAiMessage(TriageSession session, Patient patient, String content) {
        String safe = content == null || content.isBlank() ? "（无回复）" : content;
        if (safe.length() > 2000) {
            safe = safe.substring(0, 2000);
        }
        messageRepository.save(new TriageMessage(session, patient, "AI", null, safe));
    }

    private String patientCorpus(List<TriageMessage> history) {
        StringBuilder builder = new StringBuilder();
        for (TriageMessage msg : history) {
            if ("PATIENT".equals(msg.getRole()) && msg.getContent() != null && !msg.getContent().isBlank()) {
                if (builder.length() > 0) builder.append("；");
                builder.append(msg.getContent());
            }
        }
        String text = builder.toString();
        return text.length() > 800 ? text.substring(text.length() - 800) : text;
    }

    private List<RagKnowledgeHit> ragSafely(String symptomCorpus) {
        try {
            return ragKnowledgeService.search(new TriageRagSearchRequest(
                    symptomCorpus, null, null, null, null, null, null
            ));
        } catch (Exception exception) {
            return List.of();
        }
    }

    private void logResult(long startedAt, ConversationalTriageResult result, boolean ragHit) {
        String responseSummary;
        if (!result.success()) {
            responseSummary = "解析失败：" + result.errorMessage();
        } else if (result.ready()) {
            responseSummary = "ready=true；科室=" + result.departmentName()
                    + "；风险=" + result.riskLevel();
        } else {
            String reply = result.reply() == null ? "" : result.reply();
            responseSummary = "ready=false；reply=" + (reply.length() > 80 ? reply.substring(0, 80) : reply);
        }
        aiCallLogService.log(
                "TRIAGE_CONVERSATION",
                result.model(),
                result.modelUsed(),
                !result.modelUsed(),
                ragHit,
                "对话轮回（含完整历史）",
                responseSummary,
                result.errorMessage(),
                System.currentTimeMillis() - startedAt
        );
    }
}
