package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.repository.TriageResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MedicalRecordAiService {

    private final LlmClientService llmClientService;
    private final MedicalRecordAiResponseParser parser;
    private final TriageResultRepository triageResultRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final ExamResultRepository examResultRepository;
    private final AiCallLogService aiCallLogService;
    private final AiPromptTemplateService promptTemplateService;

    public MedicalRecordAiService(LlmClientService llmClientService,
                                  MedicalRecordAiResponseParser parser,
                                  TriageResultRepository triageResultRepository,
                                  MedicalRecordRepository medicalRecordRepository,
                                  ExamResultRepository examResultRepository,
                                  AiCallLogService aiCallLogService,
                                  AiPromptTemplateService promptTemplateService) {
        this.llmClientService = llmClientService;
        this.parser = parser;
        this.triageResultRepository = triageResultRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.examResultRepository = examResultRepository;
        this.aiCallLogService = aiCallLogService;
        this.promptTemplateService = promptTemplateService;
    }

    @Transactional(readOnly = true)
    public MedicalRecordDraftResponse generate(ConsultationRecord consultation) {
        long startedAt = System.currentTimeMillis();
        String prompt = buildPrompt(consultation);
        LlmCallResult callResult = llmClientService.chat(prompt);
        if (callResult.success()) {
            MedicalRecordDraftResponse parsed = parser.parse(
                    callResult.content(),
                    consultation.getId(),
                    consultation.getRegistration().getId(),
                    consultation.getPatient().getId(),
                    consultation.getPatient().getName(),
                    consultation.getPatient().getAge(),
                    consultation.getPatient().getGender()
            ).orElse(null);
            if (parsed != null) {
                parsed = parsed.withEvidenceSummary(evidenceSummary(consultation));
                logBusinessResult(startedAt, consultation, parsed, callResult.model(), null);
                return parsed;
            }
        }
        MedicalRecordDraftResponse mock = mockDraft(consultation);
        mock = mock.withEvidenceSummary(evidenceSummary(consultation));
        String error = callResult.success() ? "模型返回内容解析失败，已使用规则草稿" : callResult.errorMessage();
        logBusinessResult(startedAt, consultation, mock, callResult.model(), error);
        return mock;
    }

    private String buildPrompt(ConsultationRecord consultation) {
        Long patientId = consultation.getPatient().getId();
        TriageResult triage = triageResultRepository
                .findTopByPatientIdAndStatusOrderByCreatedAtDesc(patientId, "CONFIRMED")
                .orElse(null);
        List<MedicalRecord> records = medicalRecordRepository.findTop2ByPatientIdOrderByVisitTimeDesc(patientId);
        List<ExamResult> exams = examResultRepository.findTop2ByPatientIdOrderByExamTimeDesc(patientId);

        StringBuilder prompt = new StringBuilder();
        prompt.append(promptTemplateService.getTemplateOrDefault(
                        "MEDICAL_RECORD",
                        "请根据医生问诊记录生成结构化电子病历草稿，必须由医生确认后生效。"
                )).append("\n");
        prompt.append("请只返回 JSON。字段包括：")
                .append("chiefComplaint,presentIllness,pastHistory,physicalExam,diagnosis,treatmentAdvice。\n")
                .append("患者：").append(consultation.getPatient().getName())
                .append("，年龄：").append(consultation.getPatient().getAge())
                .append("，性别：").append(consultation.getPatient().getGender()).append("\n")
                .append("主诉：").append(consultation.getChiefComplaint()).append("\n")
                .append("现病史：").append(consultation.getPresentIllness()).append("\n")
                .append("既往史：").append(consultation.getPastHistory()).append("\n")
                .append("体格检查：").append(consultation.getPhysicalExam()).append("\n")
                .append("初步诊断：").append(consultation.getInitialDiagnosis()).append("\n")
                .append("问诊备注：").append(consultation.getNote()).append("\n");
        if (triage != null) {
            prompt.append("AI 分诊：").append(triage.getRiskLevel()).append("，")
                    .append(triage.getReason()).append("\n");
        }
        if (!records.isEmpty()) {
            prompt.append("历史病历：");
            records.forEach(record -> prompt.append(record.getDiagnosis()).append("；"));
            prompt.append("\n");
        }
        if (!exams.isEmpty()) {
            prompt.append("近期检查：");
            exams.forEach(exam -> prompt.append(exam.getExamItem()).append(" ").append(exam.getSummary()).append("；"));
            prompt.append("\n");
        }
        prompt.append("请保持医疗辅助性质，最终诊断和治疗方案需要医生确认。");
        return prompt.toString();
    }

    private MedicalRecordDraftResponse mockDraft(ConsultationRecord consultation) {
        String diagnosis = blankToDefault(consultation.getInitialDiagnosis(), "待医生进一步明确诊断");
        String treatmentAdvice = buildTreatmentAdvice(consultation, diagnosis);
        return new MedicalRecordDraftResponse(
                consultation.getId(),
                consultation.getRegistration().getId(),
                consultation.getPatient().getId(),
                consultation.getPatient().getName(),
                consultation.getPatient().getAge(),
                consultation.getPatient().getGender(),
                consultation.getChiefComplaint(),
                blankToDefault(consultation.getPresentIllness(),
                        "患者因“" + consultation.getChiefComplaint() + "”就诊，症状演变及伴随症状待进一步补充。"),
                blankToDefault(consultation.getPastHistory(),
                        blankToDefault(consultation.getPatient().getPastHistory(), "既往史未见特殊记录。")),
                blankToDefault(consultation.getPhysicalExam(), "一般情况可，生命体征及专科查体请医生补充。"),
                diagnosis,
                treatmentAdvice,
                false,
                true
        );
    }

    private String buildTreatmentAdvice(ConsultationRecord consultation, String diagnosis) {
        StringBuilder advice = new StringBuilder();
        advice.append("结合问诊记录，建议完善相关检查，动态观察病情变化。");
        if (consultation.getPatient().getAllergyHistory() != null && !consultation.getPatient().getAllergyHistory().isBlank()) {
            advice.append("注意过敏史：").append(consultation.getPatient().getAllergyHistory()).append("。");
        }
        advice.append("当前诊断倾向为：").append(diagnosis).append("，具体治疗方案由医生确认。");
        return advice.toString();
    }

    private void logBusinessResult(long startedAt,
                                   ConsultationRecord consultation,
                                   MedicalRecordDraftResponse response,
                                   String model,
                                   String errorMessage) {
        aiCallLogService.log(
                "MEDICAL_RECORD_GENERATE",
                model,
                response.modelUsed(),
                response.mockUsed(),
                true,
                "consultationId=" + consultation.getId() + "；patientId=" + consultation.getPatient().getId()
                        + "；主诉：" + blankToDefault(consultation.getChiefComplaint(), ""),
                "诊断：" + blankToDefault(response.diagnosis(), "")
                        + "；治疗意见：" + blankToDefault(response.treatmentAdvice(), ""),
                errorMessage,
                System.currentTimeMillis() - startedAt,
                response.evidenceSummary()
        );
    }

    private AiEvidenceSummary evidenceSummary(ConsultationRecord consultation) {
        return new AiEvidenceSummary(
                AiEvidenceSummary.REVIEW_REQUIRED,
                "MIXED",
                1,
                0,
                0,
                false,
                List.of("SOURCE_TRACE_UNAVAILABLE"),
                AiEvidenceClaim.opaqueReference("medical-record", consultation.getId()),
                List.of(new AiEvidenceClaim("medical-record-context", "MEDICAL_RECORD_CONTEXT",
                        "病历草稿使用了当前问诊及既有临床上下文", "encounter-context", null,
                        "UNREVIEWED", "CURRENT_ENCOUNTER", "CURRENT_RECORD", null, null, "UNKNOWN", "NONE"))
        );
    }

    private String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
