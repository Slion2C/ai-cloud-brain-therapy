package com.cloudbrain.admin.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import org.springframework.stereotype.Service;

@Service
public class CurrentAdminService {

    public static final String CURRENT_ADMIN_ATTRIBUTE = CurrentAdminService.class.getName() + ".currentAdmin";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;

    public CurrentAdminService(JwtTokenService jwtTokenService,
                               AuthInternalClient authInternalClient) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
    }

    public AuthInternalClient.AdminAccountSummary requireAdmin(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.AdminToken adminToken = jwtTokenService.parseAdminToken(token);
        AuthInternalClient.AdminAccountSummary account = authInternalClient.adminAccount(adminToken.adminAccountId());
        if (account == null) {
            throw new BusinessException(401, "管理员账号不存在");
        }
        if (!Boolean.TRUE.equals(account.enabled())) {
            throw new BusinessException(403, "管理员账号不可用");
        }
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
