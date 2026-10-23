package com.cloudbrain.admin.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import org.springframework.stereotype.Service;

@Service
public class CurrentAdminService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AdminAccountRepository adminAccountRepository;

    public CurrentAdminService(JwtTokenService jwtTokenService,
                               AdminAccountRepository adminAccountRepository) {
        this.jwtTokenService = jwtTokenService;
        this.adminAccountRepository = adminAccountRepository;
    }

    public AdminAccount requireAdmin(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.AdminToken adminToken = jwtTokenService.parseAdminToken(token);
        AdminAccount account = adminAccountRepository.findById(adminToken.adminAccountId())
                .orElseThrow(() -> new BusinessException(401, "管理员账号不存在"));
        if (!Boolean.TRUE.equals(account.getEnabled())) {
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