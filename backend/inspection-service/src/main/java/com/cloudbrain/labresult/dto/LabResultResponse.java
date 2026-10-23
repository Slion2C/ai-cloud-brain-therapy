package com.cloudbrain.labresult.dto;

import com.cloudbrain.labresult.domain.LabResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
        LocalDateTime createdAt,
        String reportStatus,
        Integer reportVersion,
        LocalDateTime publishedAt,
        LocalDateTime reviewedAt,
        String reviewedBy,
        boolean criticalFlag,
        String criticalMessage,
        List<LabMetricResponse> metrics
) {
    public record LabMetricResponse(String analyteName, Double valueNumeric, String valueText, String unit,
                                    Double referenceLow, Double referenceHigh, String referenceText,
                                    String abnormalFlag, boolean criticalFlag) {}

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
                result.getCreatedAt(),
                "PUBLISHED",
                1,
                result.getCreatedAt(),
                result.getCreatedAt(),
                result.getDoctor() == null ? null : result.getDoctor().getName(),
                isCritical(result.getAbnormalFlags()),
                isCritical(result.getAbnormalFlags()) ? result.getAbnormalFlags() : null,
                metrics(result)
        );
    }

    private static List<LabMetricResponse> metrics(LabResult result) {
        if (result.getSnapshotJson() == null || result.getSnapshotJson().isBlank()) return List.of();
        try {
            JsonNode metrics = new ObjectMapper().readTree(result.getSnapshotJson()).path("metrics");
            if (!metrics.isArray()) return List.of();
            List<LabMetricResponse> values = new ArrayList<>();
            for (JsonNode metric : metrics) {
                Double numeric = number(metric.path("rawValue").asText(null));
                Double low = number(metric.path("lower").asText(null));
                Double high = number(metric.path("upper").asText(null));
                String flag = metric.path("reportedFlag").asText("");
                values.add(new LabMetricResponse(metric.path("name").asText(""), numeric,
                        metric.path("rawValue").asText(""), metric.path("unit").asText(""), low, high,
                        metric.path("referenceText").asText(""), flag, isCritical(flag)));
            }
            return values;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static Double number(String value) {
        if (value == null || value.isBlank()) return null;
        try { return Double.valueOf(value.replace(",", "")); } catch (NumberFormatException ignored) { return null; }
    }

    private static boolean isCritical(String flags) {
        if (flags == null) return false;
        String value = flags.toUpperCase();
        return value.contains("CRITICAL") || value.contains("危急") || value.contains("紧急");
    }

    private static String sourceLabel(String source) {
        if ("LAB_DOCTOR_ENTRY".equals(source)) {
            return "检验医生录入";
        }
        return "演示数据";
    }
}
