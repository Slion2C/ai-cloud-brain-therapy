package com.cloudbrain.consultation.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.consultation.dto.ConsultationDetailResponse;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultation")
public class ConsultationController {

    private final OutpatientCurrentUserService currentUserService;
    private final ConsultationService consultationService;

    public ConsultationController(OutpatientCurrentUserService currentUserService,
                                  ConsultationService consultationService) {
        this.currentUserService = currentUserService;
        this.consultationService = consultationService;
    }

    @PostMapping("/save")
    public Result<ConsultationSaveResponse> save(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                 @RequestBody ConsultationSaveRequest request) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(consultationService.save(account, request));
    }

    @GetMapping("/current")
    public Result<ConsultationDetailResponse> current(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                      @RequestParam Long registrationId) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(consultationService.current(account, registrationId));
    }
}
