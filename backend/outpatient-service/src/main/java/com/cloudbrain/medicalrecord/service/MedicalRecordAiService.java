package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class MedicalRecordAiService {

    private final MedicalRecordRepository medicalRecordRepository;
    private final InspectionInternalClient inspectionInternalClient;
    private final AiInternalClient aiInternalClient;
    private final com.cloudbrain.registration.service.TriageForPrompt triage;

    public MedicalRecordAiService(MedicalRecordRepository medicalRecordRepository,
                                  InspectionInternalClient inspectionInternalClient,
                                  AiInternalClient aiInternalClient,
                                  com.cloudbrain.registration.service.TriageForPrompt triage) {
        this.medicalRecordRepository = medicalRecordRepository;
        this.inspectionInternalClient = inspectionInternalClient;
        this.aiInternalClient = aiInternalClient;
        this.triage = triage;
    }

    @Transactional(readOnly = true)
    public MedicalRecordDraftResponse generate(ConsultationRecord consultation, String transcriptSegments) {
        AiInternalClient.MedicalRecordGenerateRequest request = new AiInternalClient.MedicalRecordGenerateRequest(
                consultation.getId(),
                consultation.getRegistration().getId(),
                consultation.getPatient().getId(),
                consultation.getPatient().getName(),
                consultation.getPatient().getAge(),
                consultation.getPatient().getGender(),
                consultation.getChiefComplaint(),
                consultation.getPresentIllness(),
                consultation.getPastHistory(),
                consultation.getPhysicalExam(),
                consultation.getInitialDiagnosis(),
                consultation.getNote(),
                triage.summary(consultation.getRegistration()),
                historicalRecordSummary(consultation.getPatient().getId()),
                clinicalResultSummary(consultation.getPatient().getId()),
                transcriptSegments
        );
        try {
            AiInternalClient.MedicalRecordDraft draft = aiInternalClient.generateMedicalRecord(request);
            if (draft != null) {
                return new MedicalRecordDraftResponse(
                        draft.consultationId(),
                        draft.registrationId(),
                        draft.patientId(),
                        draft.patientName(),
                        draft.age(),
                        draft.gender(),
                        draft.chiefComplaint(),
                        draft.presentIllness(),
                        draft.pastHistory(),
                        draft.physicalExam(),
                        draft.diagnosis(),
                        draft.treatmentAdvice(),
                        draft.modelUsed(),
                        draft.mockUsed(),
                        draft.evidenceSummary()
                );
            }
        } catch (RuntimeException ignored) {
            // AI service is optional for the outpatient flow; local rule draft keeps the clinic usable.
        }
        return mockDraft(consultation);
    }

    private String historicalRecordSummary(Long patientId) {
        List<MedicalRecord> records = medicalRecordRepository.findTop2ByPatientIdOrderByVisitTimeDesc(patientId);
        if (records.isEmpty()) {
            return "";
        }
        return records.stream()
                .map(record -> blankToDefault(record.getDiagnosis(), "") + "；" + blankToDefault(record.getTreatmentAdvice(), ""))
                .collect(Collectors.joining("\n"));
    }

    private String clinicalResultSummary(Long patientId) {
        try {
            List<InspectionInternalClient.ClinicalResultSummary> results =
                    inspectionInternalClient.recentClinicalResults(patientId, 2);
            if (results == null || results.isEmpty()) {
                return "";
            }
            return results.stream()
                    .map(result -> blankToDefault(result.itemName(), "") + "：" + blankToDefault(result.summary(), ""))
                    .collect(Collectors.joining("\n"));
        } catch (RuntimeException ignored) {
            return "";
        }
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

    private String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
