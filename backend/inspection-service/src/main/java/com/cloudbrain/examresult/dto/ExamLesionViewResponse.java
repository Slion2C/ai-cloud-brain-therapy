package com.cloudbrain.examresult.dto;

import com.cloudbrain.examlesion.domain.ExamLesion;

import java.util.List;

public record ExamLesionViewResponse(
        String status,
        String modelKey,
        String coordinateSystem,
        List<LesionMarker> lesions,
        String message
) {
    public record Coordinates(Double x, Double y, Double z) {}

    public record LesionMarker(
            String lesionId,
            String organ,
            String side,
            String positionLabel,
            Coordinates coordinates,
            String measurementText,
            String description,
            String doctorNote,
            String source,
            String status
    ) {
        public static LesionMarker of(ExamLesion lesion) {
            return new LesionMarker(
                    lesion.getLesionId(), lesion.getOrgan(), lesion.getSide(), lesion.getPositionLabel(),
                    new Coordinates(lesion.getX(), lesion.getY(), lesion.getZ()), lesion.getMeasurementText(),
                    lesion.getDescription(), lesion.getDoctorNote(), lesion.getSource(), lesion.getStatus()
            );
        }
    }

    public static ExamLesionViewResponse ready(List<ExamLesion> lesions) {
        return new ExamLesionViewResponse("READY", "human-neutral-v1", "ANATOMICAL_NORMALIZED_V1",
                lesions.stream().map(LesionMarker::of).toList(), null);
    }

    public static ExamLesionViewResponse empty() {
        return new ExamLesionViewResponse("EMPTY", "human-neutral-v1", "ANATOMICAL_NORMALIZED_V1", List.of(),
                "本次检查暂无已确认病灶");
    }

    public static ExamLesionViewResponse unsupported() {
        return new ExamLesionViewResponse("UNSUPPORTED", null, null, List.of(), "当前检查类型暂不支持三维病灶视图");
    }

    public static ExamLesionViewResponse unavailable(List<ExamLesion> lesions) {
        List<ExamLesion> safe = lesions == null ? List.of() : lesions;
        return new ExamLesionViewResponse("UNAVAILABLE", "human-neutral-v1", "ANATOMICAL_NORMALIZED_V1",
                safe.stream().map(LesionMarker::of).toList(),
                "病灶定位资料暂不可用");
    }

    public static ExamLesionViewResponse unavailable() {
        return unavailable(List.of());
    }
}
