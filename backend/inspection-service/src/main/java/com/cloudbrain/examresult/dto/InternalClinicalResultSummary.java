package com.cloudbrain.examresult.dto;

import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.labresult.domain.LabResult;

import java.time.LocalDateTime;

public record InternalClinicalResultSummary(
        String resultType,
        Long resultId,
        Long patientId,
        Long registrationId,
        String itemName,
        String resultNo,
        String summary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        LocalDateTime resultTime
) {
    public static InternalClinicalResultSummary fromExam(ExamResult result) {
        return new InternalClinicalResultSummary(
                "EXAM",
                result.getId(),
                result.getPatient().getId(),
                result.getRegistration() == null ? null : result.getRegistration().getId(),
                result.getExamItem(),
                result.getExamNo(),
                result.getSummary(),
                result.getAbnormalFlags(),
                result.getDoctorInterpretation(),
                result.getAiInterpretation(),
                result.getExamTime()
        );
    }

    public static InternalClinicalResultSummary fromLab(LabResult result) {
        return new InternalClinicalResultSummary(
                "LAB",
                result.getId(),
                result.getPatient().getId(),
                result.getRegistration() == null ? null : result.getRegistration().getId(),
                result.getLabItemName(),
                result.getLabNo(),
                result.getResultSummary(),
                result.getAbnormalFlags(),
                result.getDoctorInterpretation(),
                result.getAiInterpretation(),
                result.getLabTime()
        );
    }
}
