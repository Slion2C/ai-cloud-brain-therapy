package com.cloudbrain.doctor.controller;

import com.cloudbrain.auth.service.ClientIpResolver;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.dto.StudentRegisterRequest;
import com.cloudbrain.doctor.service.DoctorAuthService;
import com.cloudbrain.doctor.service.StudentRegisterRateLimiter;
import com.cloudbrain.doctor.service.StudentRegisterService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {

    private final DoctorAuthService doctorAuthService;
    private final StudentRegisterService studentRegisterService;
    private final StudentRegisterRateLimiter rateLimiter;

    public DoctorController(DoctorAuthService doctorAuthService,
                            StudentRegisterService studentRegisterService,
                            StudentRegisterRateLimiter rateLimiter) {
        this.doctorAuthService = doctorAuthService;
        this.studentRegisterService = studentRegisterService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/login")
    public Result<DoctorLoginResponse> login(@Valid @RequestBody DoctorLoginRequest request,
                                             HttpServletRequest http) {
        return Result.success(doctorAuthService.login(request, ClientIpResolver.resolve(http)));
    }

    /** Public. Creates a student account only; the caller logs in afterwards through /login. */
    @PostMapping("/student-register")
    public Result<Map<String, String>> studentRegister(@Valid @RequestBody StudentRegisterRequest request,
                                                       HttpServletRequest http) {
        if (!rateLimiter.tryAcquire(clientIp(http))) {
            throw new BusinessException(429, "操作过于频繁，请一分钟后再试");
        }
        return Result.success(Map.of("username", studentRegisterService.register(request)));
    }

    /**
     * The gateway appends the address it saw to X-Forwarded-For, so the last hop is trustworthy;
     * earlier hops come from the client and could be forged to dodge the limit.
     */
    static String clientIp(HttpServletRequest http) {
        return ClientIpResolver.resolve(http);
    }
}
