package com.cloudbrain.healthadvice.controller;

import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.Result;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.healthadvice.service.HealthAdviceService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/ai/health-advice")
public class AiHealthAdviceController {

    private final CurrentPatientService currentPatientService;
    private final HealthAdviceService healthAdviceService;
    private final SseStreamService sseStreamService;

    public AiHealthAdviceController(CurrentPatientService currentPatientService,
                                    HealthAdviceService healthAdviceService,
                                    SseStreamService sseStreamService) {
        this.currentPatientService = currentPatientService;
        this.healthAdviceService = healthAdviceService;
        this.sseStreamService = sseStreamService;
    }

    @PostMapping("/generate")
    public Result<HealthAdviceResponse> generate(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(healthAdviceService.generate(patient));
    }

    @PostMapping(path = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody generateStream(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return sseStreamService.stream(
                () -> healthAdviceService.generate(patient),
                this::summarize
        );
    }

    private String summarize(HealthAdviceResponse response) {
        return String.join("\n",
                String.join("；", response.dietAdvice()),
                String.join("；", response.lifestyleAdvice()),
                String.join("；", response.exerciseAdvice()),
                String.join("；", response.medicationNotes()),
                response.followUpReminder());
    }
}

