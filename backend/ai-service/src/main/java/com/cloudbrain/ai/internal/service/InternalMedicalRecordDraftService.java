package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordRequest;
import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordResponse;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class InternalMedicalRecordDraftService {

    private static final Logger log = LoggerFactory.getLogger(InternalMedicalRecordDraftService.class);

    private final LlmClientService llmClientService;
    private final MedicalRecordPromptBuilder promptBuilder;
    private final MedicalRecordResponseParser responseParser;
    private final AiCallLogService aiCallLogService;

    public InternalMedicalRecordDraftService(LlmClientService llmClientService,
                                             MedicalRecordPromptBuilder promptBuilder,
                                             MedicalRecordResponseParser responseParser,
                                             AiCallLogService aiCallLogService) {
        this.llmClientService = llmClientService;
        this.promptBuilder = promptBuilder;
        this.responseParser = responseParser;
        this.aiCallLogService = aiCallLogService;
    }

    public InternalAiMedicalRecordResponse generate(InternalAiMedicalRecordRequest request) {
        long startedAt = System.currentTimeMillis();
        String prompt = promptBuilder.build(request);
        LlmCallResult callResult = llmClientService.chat(prompt);
        MedicalRecordResponseParser.ParseResult parsed = responseParser.parse(callResult);

        if (parsed.success()) {
            MedicalRecordResponseParser.Draft draft = parsed.draft();
            InternalAiMedicalRecordResponse response = new InternalAiMedicalRecordResponse(
                    request.consultationId(),
                    request.registrationId(),
                    request.patientId(),
                    request.patientName(),
                    request.age(),
                    request.gender(),
                    fallback(draft.chiefComplaint(), request.chiefComplaint(), "主诉待补充"),
                    fallback(draft.presentIllness(), request.presentIllness(), "现病史待补充"),
                    fallback(draft.pastHistory(), request.pastHistory(), "既往史未见特殊记录"),
                    fallback(draft.physicalExam(), request.physicalExam(), "查体待补充"),
                    fallback(draft.diagnosis(), request.initialDiagnosis(), "待进一步明确诊断"),
                    blankToDefault(draft.treatmentAdvice(),
                            "结合本次问诊记录，建议完善必要检查，动态观察病情变化，最终诊疗方案由医生确认。"),
                    true,
                    false,
                    evidenceSummary(request, true)
            );
            aiCallLogService.log(
                    "MEDICAL_RECORD",
                    parsed.model(),
                    true,
                    false,
                    hasContext(request),
                    requestSummary(request),
                    "LLM 病历草稿：" + truncate(response.diagnosis(), 80),
                    null,
                    System.currentTimeMillis() - startedAt,
                    response.evidenceSummary()
            );
            return response;
        }

        log.warn("[MedicalRecordDraft] LLM unavailable, fall back to local template: {}", parsed.errorMessage());
        InternalAiMedicalRecordResponse fallback = mockDraft(request);
        aiCallLogService.log(
                "MEDICAL_RECORD",
                parsed.model(),
                false,
                true,
                hasContext(request),
                requestSummary(request),
                "降级到本地模板：" + truncate(fallback.diagnosis(), 80),
                parsed.errorMessage(),
                System.currentTimeMillis() - startedAt,
                fallback.evidenceSummary()
        );
        return fallback;
    }

    private InternalAiMedicalRecordResponse mockDraft(InternalAiMedicalRecordRequest request) {
        String diagnosis = blankToDefault(request.initialDiagnosis(), "待进一步明确诊断");
        String presentIllness = blankToDefault(request.presentIllness(),
                "患者因“" + blankToDefault(request.chiefComplaint(), "不适症状")
                        + "”就诊，症状演变和伴随症状需结合问诊补充。");
        String physicalExam = blankToDefault(request.physicalExam(),
                "一般情况可，生命体征及专科查体请医生补充。");
        StringBuilder treatmentAdvice = new StringBuilder("结合本次问诊记录");
        if (!isBlank(request.triageSummary())) {
            treatmentAdvice.append("、AI 分诊摘要");
        }
        if (!isBlank(request.clinicalResultSummary())) {
            treatmentAdvice.append("和检查/检验结果");
        }
        treatmentAdvice.append("，建议完善必要检查，动态观察病情变化，最终诊疗方案由医生确认。");

        return new InternalAiMedicalRecordResponse(
                request.consultationId(),
                request.registrationId(),
                request.patientId(),
                request.patientName(),
                request.age(),
                request.gender(),
                blankToDefault(request.chiefComplaint(), "主诉待补充"),
                presentIllness,
                blankToDefault(request.pastHistory(), "既往史未见特殊记录"),
                physicalExam,
                diagnosis,
                treatmentAdvice.toString(),
                false,
                true,
                evidenceSummary(request, false)
        );
    }

    /**
     * Medical-record drafts combine conversation, triage and historical results.  Those
     * inputs are not individually version-bound in this endpoint, so the safe status is
     * always review-required until the doctor confirms the draft.
     */
    private AiEvidenceSummary evidenceSummary(InternalAiMedicalRecordRequest request, boolean modelUsed) {
        boolean hasContext = hasContext(request);
        java.util.List<AiEvidenceClaim> claims = hasContext
                ? java.util.List.of(new AiEvidenceClaim("medical-record-context", "MEDICAL_RECORD_CONTEXT",
                "病历草稿使用了已提供的分诊、历史病历或临床结果上下文", "encounter-context", null,
                "UNREVIEWED", "CURRENT_ENCOUNTER", "CURRENT_RECORD", null, null, "UNKNOWN", "NONE"))
                : java.util.List.of();
        return new AiEvidenceSummary(
                AiEvidenceSummary.REVIEW_REQUIRED,
                hasContext ? "MIXED" : "NONE",
                1,
                0,
                0,
                false,
                java.util.List.of(hasContext ? "SOURCE_TRACE_UNAVAILABLE" : "NO_VERIFIABLE_SOURCE"),
                AiEvidenceClaim.opaqueReference("medical-record", request.consultationId()), claims
        );
    }

    private boolean hasContext(InternalAiMedicalRecordRequest request) {
        return !isBlank(request.triageSummary())
                || !isBlank(request.historicalRecordSummary())
                || !isBlank(request.clinicalResultSummary());
    }

    private String requestSummary(InternalAiMedicalRecordRequest request) {
        // The call log keeps no patient name.
        StringBuilder sb = new StringBuilder("年龄：").append(request.age() == null ? "-" : request.age());
        sb.append("；主诉：").append(blankToDefault(request.chiefComplaint(), "-"));
        sb.append("；初步诊断：").append(blankToDefault(request.initialDiagnosis(), "-"));
        return truncate(sb.toString(), 500);
    }

    private String fallback(String preferred, String requestValue, String defaultValue) {
        if (!isBlank(preferred)) return preferred;
        if (!isBlank(requestValue)) return requestValue;
        return defaultValue;
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String blankToDefault(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }
}
