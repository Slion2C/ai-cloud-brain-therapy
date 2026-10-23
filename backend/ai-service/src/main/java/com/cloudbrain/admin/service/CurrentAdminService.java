package com.cloudbrain.admin.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

@Service
public class CurrentAdminService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;
    private final EntityManager entityManager;

    public CurrentAdminService(JwtTokenService jwtTokenService,
                               AuthInternalClient authInternalClient,
                               EntityManager entityManager) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
        this.entityManager = entityManager;
    }

    public AdminAccount requireAdmin(String authorization) {
        JwtTokenService.AdminToken adminToken = jwtTokenService.parseAdminToken(extractToken(authorization));
        AuthInternalClient.AdminAccountSummary account = authInternalClient.adminAccount(adminToken.adminAccountId());
        if (account == null || !Boolean.TRUE.equals(account.enabled())) {
            throw new BusinessException(403, "管理员账号不可用");
        }
        return entityManager.getReference(AdminAccount.class, account.adminAccountId());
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
