package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.service.DoctorAuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {

    private final DoctorAuthService doctorAuthService;

    public DoctorController(DoctorAuthService doctorAuthService) {
        this.doctorAuthService = doctorAuthService;
    }

    @PostMapping("/login")
    public Result<DoctorLoginResponse> login(@Valid @RequestBody DoctorLoginRequest request) {
        return Result.success(doctorAuthService.login(request));
    }
}
