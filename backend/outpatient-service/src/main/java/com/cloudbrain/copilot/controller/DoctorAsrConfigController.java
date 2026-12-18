package com.cloudbrain.copilot.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/doctor/copilot/asr-config")
public class DoctorAsrConfigController {

    private final OutpatientCurrentUserService users;
    private final AiInternalClient ai;

    public DoctorAsrConfigController(OutpatientCurrentUserService users, AiInternalClient ai) {
        this.users = users;
        this.ai = ai;
    }

    @GetMapping
    public Result<DoctorAsrConfigResponse> config(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        CurrentDoctorContext doctor = users.requireDoctor(authorization);
        if (!"doctor".equals(doctor.roleId())) {
            throw new BusinessException(403, "仅门诊医生可使用接诊语音识别");
        }

        // Read only the dedicated ASR response, never the administrator's provider configuration.
        AiInternalClient.AsrConfigDetail config = ai.adminAsrConfig();
        return Result.success(new DoctorAsrConfigResponse(config.baseUrl(), config.model(),
                Boolean.TRUE.equals(config.apiKeyConfigured()), config.sessionToken()));
    }

    public record DoctorAsrConfigResponse(String baseUrl, String model,
                                          boolean apiKeyConfigured, String sessionToken) {
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> business(BusinessException exception) {
        return ResponseEntity.status(exception.getCode())
                .body(Result.fail(exception.getCode(), com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage())));
    }
}
