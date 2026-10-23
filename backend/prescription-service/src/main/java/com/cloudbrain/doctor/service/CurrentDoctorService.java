package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import org.springframework.stereotype.Service;

@Service
public class CurrentDoctorService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;

    public CurrentDoctorService(JwtTokenService jwtTokenService,
                                AuthInternalClient authInternalClient) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
    }

    public DoctorAccount requireDoctor(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.DoctorToken doctorToken = jwtTokenService.parseDoctorToken(token);
        AuthInternalClient.DoctorAccountSummary summary;
        try {
            summary = authInternalClient.doctorAccount(doctorToken.doctorAccountId());
        } catch (RuntimeException exception) {
            throw new BusinessException(401, "医生账号不存在");
        }
        if (summary == null) {
            throw new BusinessException(401, "医生账号不存在");
        }
        if (!Boolean.TRUE.equals(summary.enabled())) {
            throw new BusinessException(403, "医生账号不可用");
        }
        return DoctorAccount.currentContext(
                summary.doctorAccountId(),
                summary.username(),
                summary.name(),
                summary.roleId(),
                summary.roleName(),
                summary.departmentName(),
                summary.title(),
                summary.linkedDoctorId(),
                summary.enabled()
        );
    }

    private String extractToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw new BusinessException(401, "未登录或 Token 缺失");
        }
        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new BusinessException(401, "未登录或 Token 缺失");
        }
        return token;
    }
}
