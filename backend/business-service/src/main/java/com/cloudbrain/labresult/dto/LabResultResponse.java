package com.cloudbrain.labresult.dto;

import com.cloudbrain.labresult.domain.LabResult;

import java.time.LocalDateTime;

public record LabResultResponse(
        Long labId,
        String labNo,
        String labItemName,
        String sampleType,
        LocalDateTime labTime,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String source,
        String sourceLabel,
        Long departmentId,
        String departmentName,
        Long doctorId,
        String doctorName,
        String doctorTitle,
        LocalDateTime createdAt
) {
    public static LabResultResponse of(LabResult result) {
        return new LabResultResponse(
                result.getId(),
                result.getLabNo(),
                result.getLabItemName(),
                result.getSampleType(),
                result.getLabTime(),
                result.getResultSummary(),
                result.getAbnormalFlags(),
                result.getDoctorInterpretation(),
                result.getAiInterpretation(),
                result.getSource(),
                sourceLabel(result.getSource()),
                result.getDepartment() == null ? null : result.getDepartment().getId(),
                result.getDepartment() == null ? null : result.getDepartment().getName(),
                result.getDoctor() == null ? null : result.getDoctor().getId(),
                result.getDoctor() == null ? null : result.getDoctor().getName(),
                result.getDoctor() == null ? null : result.getDoctor().getTitle(),
                result.getCreatedAt()
        );
    }

    private static String sourceLabel(String source) {
        if ("LAB_DOCTOR_ENTRY".equals(source)) {
            return "检验医生录入";
        }
        return "演示数据";
    }
}
