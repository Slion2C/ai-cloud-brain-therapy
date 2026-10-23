package com.cloudbrain.examresult.dto;

import com.cloudbrain.examresult.domain.ExamResult;

import java.time.LocalDateTime;

public record ExamResultResponse(
        Long examId,
        String examNo,
        String examItem,
        String examType,
        LocalDateTime examTime,
        String summary,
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
    public static ExamResultResponse of(ExamResult result) {
        return new ExamResultResponse(
                result.getId(),
                result.getExamNo(),
                result.getExamItem(),
                result.getExamType(),
                result.getExamTime(),
                result.getSummary(),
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
        if ("EXAM_DOCTOR_ENTRY".equals(source)) {
            return "检查医生录入";
        }
        if ("MOCK_HOSPITAL_SYNC".equals(source)) {
            return "模拟医院检查系统同步";
        }
        return "演示数据";
    }
}
