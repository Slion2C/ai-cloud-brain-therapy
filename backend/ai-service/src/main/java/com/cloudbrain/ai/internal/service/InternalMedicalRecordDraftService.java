package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordRequest;
import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordResponse;
import org.springframework.stereotype.Service;

@Service
public class InternalMedicalRecordDraftService {

    public InternalAiMedicalRecordResponse generate(InternalAiMedicalRecordRequest request) {
        String diagnosis = blankToDefault(request.initialDiagnosis(), "待进一步明确诊断");
        String presentIllness = blankToDefault(request.presentIllness(),
                "患者因“" + blankToDefault(request.chiefComplaint(), "不适症状")
                        + "”就诊，症状演变和伴随症状需结合问诊补充。");
        String physicalExam = blankToDefault(request.physicalExam(), "一般情况可，生命体征及专科查体请医生补充。");
        String treatmentAdvice = "结合本次问诊记录";
        if (!isBlank(request.triageSummary())) {
            treatmentAdvice += "、AI 分诊摘要";
        }
        if (!isBlank(request.clinicalResultSummary())) {
            treatmentAdvice += "和检查/检验结果";
        }
        treatmentAdvice += "，建议完善必要检查，动态观察病情变化，最终诊疗方案由医生确认。";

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
                treatmentAdvice,
                false,
                true
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String blankToDefault(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }
}
