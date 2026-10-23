package com.cloudbrain.ai.consult.controller;

import com.cloudbrain.ai.consult.dto.AiConsultChatRequest;
import com.cloudbrain.ai.consult.dto.AiConsultChatResponse;
import com.cloudbrain.ai.consult.service.AiConsultChatService;
import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/ai/consult")
public class AiConsultController {

    private final CurrentPatientService currentPatientService;
    private final AiConsultChatService aiConsultChatService;
    private final SseStreamService sseStreamService;

    public AiConsultController(CurrentPatientService currentPatientService,
                               AiConsultChatService aiConsultChatService,
                               SseStreamService sseStreamService) {
        this.currentPatientService = currentPatientService;
        this.aiConsultChatService = aiConsultChatService;
        this.sseStreamService = sseStreamService;
    }

    @PostMapping("/chat")
    public Result<AiConsultChatResponse> chat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody AiConsultChatRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(aiConsultChatService.chat(patient, request));
    }

    @PostMapping(path = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody chatStream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody AiConsultChatRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return sseStreamService.stream(
                () -> aiConsultChatService.chat(patient, request),
                AiConsultChatResponse::reply
        );
    }
}

