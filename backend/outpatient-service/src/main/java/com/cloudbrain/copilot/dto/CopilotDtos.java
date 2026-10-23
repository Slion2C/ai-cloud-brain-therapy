package com.cloudbrain.copilot.dto;

import java.util.List;
import java.util.Map;

public final class CopilotDtos {
    private CopilotDtos() {}
    public record SessionRequest(Long registrationId, Long patientId) {}
    public record SegmentRequest(Long expectedVersion, Segment segment) {}
    public record Segment(String speaker, String text, String source, Double confidence, Long startMs, Long endMs, Boolean edited) {}
    public record DraftRequest(Long expectedVersion, Map<String,String> sections) {}
    public record AlertRequest(Long expectedVersion, Boolean acknowledged) {}
    public record CompleteStatus(Long registrationId, String sessionId, boolean allowed, List<String> blockingAlertIds, String reason) {}
    public record SessionResponse(String id, Long registrationId, Long patientId, Long version, String status,
                                  List<SegmentResponse> transcript, DraftResponse draft, List<AlertResponse> alerts,
                                  List<ActionResponse> actions, ContextResponse context, String updatedAt) {}
    public record SegmentResponse(String id, String speaker, String text, String source, Double confidence,
                                  Long startMs, Long endMs, boolean edited) {}
    public record DraftResponse(String id, Long version, String status, Map<String,String> sections,
                                List<String> missingFields, List<String> sourceRefs, String generatedAt,
                                boolean modelUsed, boolean mockUsed, String errorMessage) {}
    public record AlertResponse(String id, String severity, String kind, String message, List<String> sourceRefs,
                                boolean acknowledged) {}
    public record ActionResponse(String id, String type, String label, String detail, String state, List<String> sourceRefs) {}
    public record ContextResponse(String allergies, String pastHistory, String currentMedication,
                                  List<ContextItem> history, List<ResultItem> results) {}
    public record ContextItem(String id, String date, String type, String title, String detail, String sourceRef) {}
    public record ResultItem(String id, String kind, String title, String value, String status, String detail, String sourceRef) {}
}
