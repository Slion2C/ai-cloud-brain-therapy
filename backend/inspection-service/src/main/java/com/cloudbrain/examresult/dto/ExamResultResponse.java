package com.cloudbrain.examresult.dto;

import com.cloudbrain.examresult.domain.ExamResult;

import java.time.LocalDateTime;
import java.util.List;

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
        LocalDateTime createdAt,
        String reportStatus,
        Integer reportVersion,
        LocalDateTime publishedAt,
        LocalDateTime reviewedAt,
        String reviewedBy,
        boolean criticalFlag,
        String criticalMessage,
        List<ReportAttachment> attachments,
        String lesionViewStatus
) {
    public record ReportAttachment(Long id, String originalName, String mimeType, Long sizeBytes, String status) {}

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
                result.getCreatedAt(),
                "PUBLISHED",
                1,
                result.getCreatedAt(),
                result.getCreatedAt(),
                result.getDoctor() == null ? null : result.getDoctor().getName(),
                isCritical(result.getAbnormalFlags()),
                isCritical(result.getAbnormalFlags()) ? result.getAbnormalFlags() : null,
                List.of(),
                null
        );
    }

    private static boolean isCritical(String flags) {
        if (flags == null) return false;
        String value = flags.toUpperCase();
        return value.contains("CRITICAL") || value.contains("危急") || value.contains("紧急");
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
