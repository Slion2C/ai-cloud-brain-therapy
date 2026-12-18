package com.cloudbrain.admin.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.dto.AdminAccountProfile;
import com.cloudbrain.admin.dto.AdminLoginRequest;
import com.cloudbrain.admin.dto.AdminLoginResponse;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.auth.service.LoginAttemptService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAuthService {

    private static final String INVALID_CREDENTIALS = "账号或密码错误";

    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RbacService rbacService;
    private final LoginAttemptService loginAttemptService;

    @Autowired
    public AdminAuthService(AdminAccountRepository adminAccountRepository,
                            PasswordEncoder passwordEncoder,
                            JwtTokenService jwtTokenService,
                            RbacService rbacService,
                            LoginAttemptService loginAttemptService) {
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.rbacService = rbacService;
        this.loginAttemptService = loginAttemptService;
    }

    /** Convenience constructor for unit tests that do not exercise login throttling. */
    public AdminAuthService(AdminAccountRepository adminAccountRepository,
                            PasswordEncoder passwordEncoder,
                            JwtTokenService jwtTokenService,
                            RbacService rbacService) {
        this(adminAccountRepository, passwordEncoder, jwtTokenService, rbacService, new LoginAttemptService());
    }

    @Transactional(readOnly = true)
    public AdminLoginResponse login(AdminLoginRequest request) {
        return login(request, null);
    }

    @Transactional(readOnly = true)
    public AdminLoginResponse login(AdminLoginRequest request, String clientIp) {
        String identifier = request == null ? null : request.username();
        loginAttemptService.checkAllowed("admin", identifier, clientIp);
        try {
            AdminLoginResponse response = doLogin(request);
            loginAttemptService.recordSuccess("admin", identifier, clientIp);
            return response;
        } catch (BusinessException exception) {
            loginAttemptService.recordFailure("admin", identifier, clientIp);
            throw exception;
        }
    }

    private AdminLoginResponse doLogin(AdminLoginRequest request) {
        AdminAccount account = adminAccountRepository.findByUsername(request.username())
                .orElseThrow(() -> new BusinessException(400, INVALID_CREDENTIALS));
        if (!Boolean.TRUE.equals(account.getEnabled())
                || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new BusinessException(400, INVALID_CREDENTIALS);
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
