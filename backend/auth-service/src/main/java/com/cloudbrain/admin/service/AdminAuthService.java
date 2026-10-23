package com.cloudbrain.admin.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.dto.AdminAccountProfile;
import com.cloudbrain.admin.dto.AdminLoginRequest;
import com.cloudbrain.admin.dto.AdminLoginResponse;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAuthService {

    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RbacService rbacService;

    public AdminAuthService(AdminAccountRepository adminAccountRepository,
                            PasswordEncoder passwordEncoder,
                            JwtTokenService jwtTokenService,
                            RbacService rbacService) {
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.rbacService = rbacService;
    }

    @Transactional(readOnly = true)
    public AdminLoginResponse login(AdminLoginRequest request) {
        AdminAccount account = adminAccountRepository.findByUsername(request.username())
                .orElseThrow(() -> new BusinessException(404, "管理员账号不存在"));
        if (!Boolean.TRUE.equals(account.getEnabled())) {
            throw new BusinessException(403, "管理员账号不可用");
        }
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new BusinessException(400, "账号或密码错误");
        }
        String roleId = account.getRoleId() == null || account.getRoleId().isBlank()
                ? "admin"
                : account.getRoleId();
        String token = jwtTokenService.createAdminToken(account.getId(), account.getUsername(), roleId);
        return new AdminLoginResponse(
                token,
                "Bearer",
                jwtTokenService.expiresInSeconds(),
                AdminAccountProfile.of(account),
                rbacService.loginUserInfo("ADMIN", account.getId(), account.getUsername(), account.getName(), roleId)
        );
    }
}
