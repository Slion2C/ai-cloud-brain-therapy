package com.cloudbrain.patient.controller;

import com.cloudbrain.auth.service.ClientIpResolver;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.patient.dto.PatientProfile;
import com.cloudbrain.patient.dto.PatientRegisterRequest;
import com.cloudbrain.patient.dto.PatientInfoUpdateRequest;
import com.cloudbrain.patient.dto.PatientAccountSecurity;
import com.cloudbrain.patient.dto.PatientAccountCredentialsRequest;
import com.cloudbrain.patient.service.PatientAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/patient")
public class PatientAuthController {

    private final PatientAuthService patientAuthService;

    public PatientAuthController(PatientAuthService patientAuthService) {
        this.patientAuthService = patientAuthService;
    }

    @PostMapping("/register")
    public Result<PatientProfile> register(@Valid @RequestBody PatientRegisterRequest request) {
        return Result.success(patientAuthService.register(request));
    }

    @PostMapping("/login")
    public Result<PatientLoginResponse> login(@Valid @RequestBody PatientLoginRequest request,
                                              HttpServletRequest http) {
        return Result.success(patientAuthService.login(request, ClientIpResolver.resolve(http)));
    }

    @GetMapping("/info")
    public Result<PatientProfile> info(@RequestAttribute("tokenSubject") String tokenSubject,
                                       @RequestAttribute("tokenRole") String tokenRole) {
        if (!"PATIENT".equals(tokenRole)) {
            throw new BusinessException(403, "仅患者账号可访问");
        }
        try {
            return Result.success(patientAuthService.currentProfile(Long.parseLong(tokenSubject)));
        } catch (NumberFormatException exception) {
            throw new BusinessException(401, "Token 无效");
        }
    }

    @PutMapping("/info")
    public Result<PatientProfile> updateInfo(@RequestAttribute("tokenSubject") String tokenSubject,
                                             @RequestAttribute("tokenRole") String tokenRole,
                                             @Valid @RequestBody PatientInfoUpdateRequest request) {
        if (!"PATIENT".equals(tokenRole)) {
            throw new BusinessException(403, "仅患者账号可访问");
        }
        try {
            return Result.success(patientAuthService.updateProfile(Long.parseLong(tokenSubject), request));
        } catch (NumberFormatException exception) {
            throw new BusinessException(401, "Token 无效");
        }
    }

    @GetMapping("/account-security")
    public Result<PatientAccountSecurity> accountSecurity(@RequestAttribute("tokenSubject") String tokenSubject,
                                                          @RequestAttribute("tokenRole") String tokenRole) {
        return Result.success(patientAuthService.accountSecurity(requirePatientId(tokenSubject, tokenRole)));
    }

    @PostMapping("/account-credentials")
    public Result<PatientLoginResponse> accountCredentials(@RequestAttribute("tokenSubject") String tokenSubject,
                                                           @RequestAttribute("tokenRole") String tokenRole,
                                                           @Valid @RequestBody PatientAccountCredentialsRequest request) {
        return Result.success(patientAuthService.configureAccountCredentials(requirePatientId(tokenSubject, tokenRole), request));
    }

    private Long requirePatientId(String tokenSubject, String tokenRole) {
        if (!"PATIENT".equals(tokenRole)) throw new BusinessException(403, "仅患者账号可访问");
        try {
            return Long.parseLong(tokenSubject);
        } catch (NumberFormatException exception) {
            throw new BusinessException(401, "Token 无效");
        }
    }
}
