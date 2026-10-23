package com.cloudbrain.consultation.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consultation")
public class ConsultationController {

    private final CurrentDoctorService currentDoctorService;
    private final ConsultationService consultationService;

    public ConsultationController(CurrentDoctorService currentDoctorService,
                                  ConsultationService consultationService) {
        this.currentDoctorService = currentDoctorService;
        this.consultationService = consultationService;
    }

    @PostMapping("/save")
    public Result<ConsultationSaveResponse> save(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                 @RequestBody ConsultationSaveRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(consultationService.save(account, request));
    }
}
