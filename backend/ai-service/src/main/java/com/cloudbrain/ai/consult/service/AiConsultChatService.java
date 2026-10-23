package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.ai.consult.dto.ConversationalTriageResult;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.service.MockTriageAiService;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.rag.dto.KnowledgeRef;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.service.RagKnowledgeService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DepartmentSummary;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageMessage;
import com.cloudbrain.triage.domain.TriageSession;
import com.cloudbrain.triage.repository.TriageMessageRepository;
import com.cloudbrain.triage.repository.TriageSessionRepository;
import com.cloudbrain.triage.service.TriageDepartmentDoctorResolver;
import com.cloudbrain.triage.service.TriageDepartmentDoctorResolver.Resolution;
import com.cloudbrain.ai.security.EvidenceGateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Arrays;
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
    private final EvidenceGateService evidenceGateService;

    public AiConsultChatService(TriageSessionRepository sessionRepository,
                                TriageMessageRepository messageRepository,
                                TriageDraftResultService draftResultService,
                                RagKnowledgeService ragKnowledgeService,
                                TriageDepartmentDoctorResolver departmentDoctorResolver,
                                ConversationalTriagePromptBuilder promptBuilder,
                                ConversationalTriageResponseParser responseParser,
                                LlmClientService llmClientService,
                                MockTriageAiService mockTriageAiService,
                                AiCallLogService aiCallLogService,
                                EvidenceGateService evidenceGateService) {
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
        this.evidenceGateService = evidenceGateService;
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

        // Red flags are decided in code before the model is asked: a hit ends the triage as high risk with an emergency
        // message, so a model that misses the sign (or is unavailable) cannot route the patient to a normal clinic.
        List<TriageRedFlags.Hit> redFlags = TriageRedFlags.scan(symptomCorpus);
        if (!redFlags.isEmpty()) {
            return finalizeRedFlag(session, patient, redFlags, ragHits, ragHit, symptomCorpus, departments);
        }

        long startedAt = System.currentTimeMillis();
        String prompt = PromptRedactor.redact(
                promptBuilder.build(history, ragHits, whitelistNames, patientTurns),
                Arrays.asList(patient.getName(), patient.getPhone(), patient.getUsername())
        );
        ConversationalTriageResult parsed = responseParser.parse(llmClientService.chat(prompt));

        if (parsed.success()) {
            logResult(startedAt, parsed, ragHit, ragHits);
            if (parsed.ready()) {
                return finalizeAndRespond(session, patient, parsed, ragHits, ragHit, symptomCorpus, departments);
            }
            if (patientTurns >= MAX_PATIENT_TURNS) {
                return finalizeViaMock(session, patient, ragHits, ragHit, symptomCorpus, departments);
            }
                return continueAndRespond(session, patient, parsed, ragHit, ragHits);
        }
        return degrade(session, patient, parsed, patientTurns, ragHit, ragHits, symptomCorpus, departments, startedAt);
    }

    private AiConsultChatResponse continueAndRespond(TriageSession session,
                                                     Patient patient,
                                                     ConversationalTriageResult parsed,
                                                     boolean ragHit,
                                                     List<RagKnowledgeHit> ragHits) {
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
                ragHit,
                List.of(),
                evidenceGateService.evaluate(ragHit ? "MIXED" : "NONE", 0, null, validSourceCount(ragHits), false,
                        evidenceReasons(ragHits, ragHit))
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
        AiEvidenceSummary evidenceSummary = evidenceGateService.evaluate(
                ragHit ? "MIXED" : "NONE", 1, ragHit ? 1 : 0, validSourceCount(ragHits), false,
                evidenceReasons(ragHits, ragHit));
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
                ragHit,
                references(ragHits),
                evidenceSummary
        );
    }

    private AiConsultChatResponse finalizeRedFlag(TriageSession session,
                                                  Patient patient,
                                                  List<TriageRedFlags.Hit> hits,
                                                  List<RagKnowledgeHit> ragHits,
                                                  boolean ragHit,
                                                  String symptomCorpus,
                                                  List<DepartmentSummary> departments) {
        TriageRedFlags.Hit top = hits.get(0);
        // The department is only where to follow up after the emergency visit; it may stay empty.
        Resolution resolution = top.department() == null
                ? Resolution.empty()
                : departmentDoctorResolver.resolve(top.department(), departments, ragHits);
        String advice = TriageRedFlags.advice(hits);
        String reason = "规则命中紧急警示信号：" + String.join("、", hits.stream().map(TriageRedFlags.Hit::sign).toList())
                + "。" + top.reason() + "。";
        List<String> suggestions = top.crisis()
                ? List.of("立即拨打 120 或 110", "拨打全国心理援助热线 12356", "请身边的人陪伴，不要独处")
                : List.of("立即拨打 120 或前往最近的医院急诊", "不要自行驾车，尽量有人陪同", "带上正在服用的药物和既往病历");
        TriageDraftResultService.DraftResult draft = draftResultService.persistDraft(
                session, patient, symptomCorpus, DEFAULT_DURATION, resolution,
                "高风险", reason, suggestions, false, false, ragHit);
        session.markDraftReady();
        sessionRepository.save(session);
        saveAiMessage(session, patient, advice);
        AiEvidenceSummary evidenceSummary = evidenceGateService.evaluate("RULE", 1, 1, 1, false, List.of());
        aiCallLogService.log("TRIAGE_RED_FLAG", "rule", false, false, ragHit,
                "红旗规则（未调用模型）", "命中=" + String.join(",", hits.stream().map(TriageRedFlags.Hit::code).toList()), null, 0,
                evidenceSummary);
        return new AiConsultChatResponse(
                session.getSessionId(), advice, true,
                draft.draftTriageId(),
                resolution.departmentId(), resolution.departmentName(),
                resolution.doctorId(), resolution.doctorName(),
                "高风险", reason,
                false, false, ragHit,
                List.of(KnowledgeRef.redFlagRules()), evidenceSummary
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
        logResult(startedAt, failed, ragHit, ragHits);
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
                    false, true, ragHit, List.of(),
                    evidenceGateService.evaluate(ragHit ? "RAG" : "NONE", 0, null, validSourceCount(ragHits), false,
                            evidenceReasons(ragHits, ragHit))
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
        AiEvidenceSummary evidenceSummary = evidenceGateService.evaluate(
                ragHit ? "RAG" : "NONE", 1, ragHit ? 1 : 0, validSourceCount(ragHits), false,
                evidenceReasons(ragHits, ragHit));
        return new AiConsultChatResponse(
                session.getSessionId(), reply, true,
                draft.draftTriageId(),
                resolution.departmentId(),
                resolution.departmentName(),
                resolution.doctorId(),
                resolution.doctorName(),
                mock.riskLevel(), mock.reason(),
                false, true, ragHit,
                references(ragHits), evidenceSummary
        );
    }

    /** Knowledge the conclusion was built on, deduplicated; the patient sees each entry with its review state. */
    private static List<KnowledgeRef> references(List<RagKnowledgeHit> hits) {
        return hits == null ? List.of() : hits.stream().map(KnowledgeRef::of).distinct().toList();
    }

    /** A hit is usable evidence only when its provenance, version and review state are present and active. */
    private static int validSourceCount(List<RagKnowledgeHit> hits) {
        if (hits == null) return 0;
        return (int) hits.stream().filter(AiConsultChatService::validSource).count();
    }

    private static List<String> evidenceReasons(List<RagKnowledgeHit> hits, boolean ragHit) {
        if (!ragHit) return List.of("NO_RAG_SOURCE");
        boolean hasUnreviewed = hits != null && hits.stream().anyMatch(hit -> hit != null
                && hit.source() != null && !hit.source().isBlank()
                && hit.version() != null && !hit.version().isBlank());
        if (hasUnreviewed && hits.stream().anyMatch(hit -> !validSource(hit))) {
            return List.of("SOURCE_NOT_MEDICALLY_REVIEWED");
        }
        if (validSourceCount(hits) > 0) return List.of();
        return hasUnreviewed ? List.of("SOURCE_NOT_MEDICALLY_REVIEWED") : List.of("NO_VERIFIABLE_SOURCE");
    }

    private static boolean validSource(RagKnowledgeHit hit) {
        if (hit == null || hit.source() == null || hit.source().isBlank()
                || hit.version() == null || hit.version().isBlank()) return false;
        String status = hit.reviewStatus();
        // A provenance string without an explicit medical review state is not evidence for a
        // clinical conclusion. It remains visible as a citation, but forces REVIEW_REQUIRED.
        return "REVIEWED".equalsIgnoreCase(status);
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

    private void logResult(long startedAt, ConversationalTriageResult result, boolean ragHit, List<RagKnowledgeHit> ragHits) {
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
                System.currentTimeMillis() - startedAt,
                evidenceGateService.evaluate(
                        ragHit ? (result.ready() ? "MIXED" : "RAG") : "NONE",
                        result.ready() ? 1 : 0,
                        result.ready() ? (ragHit ? 1 : 0) : null,
                        validSourceCount(ragHits),
                        false,
                        evidenceReasons(ragHits, ragHit))
        );
    }
}
