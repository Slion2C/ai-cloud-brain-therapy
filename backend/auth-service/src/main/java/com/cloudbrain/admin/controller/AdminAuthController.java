package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.dto.AdminLoginRequest;
import com.cloudbrain.admin.dto.AdminLoginResponse;
import com.cloudbrain.admin.service.AdminAuthService;
import com.cloudbrain.auth.service.ClientIpResolver;
import com.cloudbrain.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @PostMapping("/login")
    public Result<AdminLoginResponse> login(@Valid @RequestBody AdminLoginRequest request,
                                            HttpServletRequest http) {
        return Result.success(adminAuthService.login(request, ClientIpResolver.resolve(http)));
    }
}
