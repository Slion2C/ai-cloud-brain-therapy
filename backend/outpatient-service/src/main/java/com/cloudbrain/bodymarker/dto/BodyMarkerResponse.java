package com.cloudbrain.bodymarker.dto;
import com.cloudbrain.bodymarker.domain.BodyMarker;
import java.time.LocalDateTime;
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record BodyMarkerResponse(Long id,Long registrationId,String source,String markerType,String status,String anatomyId,String anatomyLabel,String side,String surface,String layer,String description,String severity,String onset,String doctorNote,String returnReason,String modelVersion,LocalDateTime createdAt,LocalDateTime updatedAt,LocalDateTime reviewedAt) {
 public static BodyMarkerResponse of(BodyMarker m, boolean patientView){return new BodyMarkerResponse(m.getId(),m.getRegistration().getId(),m.getSource(),m.getMarkerType(),m.getStatus(),m.getAnatomyId(),m.getAnatomyLabel(),m.getSide(),m.getSurface(),m.getLayer(),m.getDescription(),m.getSeverity(),m.getOnset(),patientView?null:m.getDoctorNote(),m.getReturnReason(),m.getModelVersion(),m.getCreatedAt(),m.getUpdatedAt(),m.getReviewedAt());}
}
