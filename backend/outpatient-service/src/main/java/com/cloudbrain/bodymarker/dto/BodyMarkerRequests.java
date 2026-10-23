package com.cloudbrain.bodymarker.dto;
public final class BodyMarkerRequests {
    private BodyMarkerRequests() {}
    public record Create(String markerType,String anatomyId,String anatomyLabel,String side,String surface,String layer,String description,String severity,String onset,String doctorNote,String modelVersion) {}
    public record Update(String anatomyId,String anatomyLabel,String side,String surface,String layer,String description,String severity,String onset,String doctorNote) {}
    public record Review(String action,String reason) {}
}
