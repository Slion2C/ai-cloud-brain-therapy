package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

@Service
public class CurrentDoctorService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;
    private final EntityManager entityManager;

    public CurrentDoctorService(JwtTokenService jwtTokenService,
                                AuthInternalClient authInternalClient,
                                EntityManager entityManager) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
        this.entityManager = entityManager;
    }

    public DoctorAccount requireDoctor(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.DoctorToken doctorToken = jwtTokenService.parseDoctorToken(token);
        AuthInternalClient.DoctorAccountSummary summary = authInternalClient.doctorAccount(doctorToken.doctorAccountId());
        if (summary == null) {
            throw new BusinessException(401, "医生账号不存在");
        }
        if (!summary.enabled()) {
            throw new BusinessException(403, "医生账号不可用");
        }
        // The controller calls this outside the workflow transaction (open-in-view is disabled).
        // Return initialized account fields so role/enabled checks do not access a detached proxy.
        DoctorAccount account = entityManager.find(DoctorAccount.class, summary.doctorAccountId());
        if (account == null) throw new BusinessException(401, "医生账号不存在");
        return account;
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
