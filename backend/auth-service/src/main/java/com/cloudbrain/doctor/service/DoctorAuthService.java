package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.auth.service.LoginAttemptService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorAccountResponse;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorAuthService {

    private static final String INVALID_CREDENTIALS = "账号或密码错误";

    private final DoctorAccountRepository doctorAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RbacService rbacService;
    private final LoginAttemptService loginAttemptService;

    @Autowired
    public DoctorAuthService(DoctorAccountRepository doctorAccountRepository,
                             PasswordEncoder passwordEncoder,
                             JwtTokenService jwtTokenService,
                             RbacService rbacService,
                             LoginAttemptService loginAttemptService) {
        this.doctorAccountRepository = doctorAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.rbacService = rbacService;
        this.loginAttemptService = loginAttemptService;
    }

    /** Convenience constructor for unit tests that do not exercise login throttling. */
    public DoctorAuthService(DoctorAccountRepository doctorAccountRepository,
                             PasswordEncoder passwordEncoder,
                             JwtTokenService jwtTokenService,
                             RbacService rbacService) {
        this(doctorAccountRepository, passwordEncoder, jwtTokenService, rbacService, new LoginAttemptService());
    }

    @Transactional(readOnly = true)
    public DoctorLoginResponse login(DoctorLoginRequest request) {
        return login(request, null);
    }

    @Transactional(readOnly = true)
    public DoctorLoginResponse login(DoctorLoginRequest request, String clientIp) {
        String identifier = request == null ? null : request.username();
        loginAttemptService.checkAllowed("doctor", identifier, clientIp);
        try {
            DoctorLoginResponse response = doLogin(request);
            loginAttemptService.recordSuccess("doctor", identifier, clientIp);
            return response;
        } catch (BusinessException exception) {
            loginAttemptService.recordFailure("doctor", identifier, clientIp);
            throw exception;
        }
    }

    private DoctorLoginResponse doLogin(DoctorLoginRequest request) {
        DoctorAccount account = doctorAccountRepository.findByUsername(request.username())
                .orElseThrow(() -> new BusinessException(400, INVALID_CREDENTIALS));
        if (!Boolean.TRUE.equals(account.getEnabled())
                || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new BusinessException(400, INVALID_CREDENTIALS);
        }
        String token = jwtTokenService.createDoctorToken(account.getId(), account.getUsername(), account.getRoleId());
        return new DoctorLoginResponse(
                token,
                "Bearer",
                jwtTokenService.expiresInSeconds(),
                DoctorAccountResponse.of(account),
                rbacService.loginUserInfo("DOCTOR", account.getId(), account.getUsername(), account.getName(),
                        account.getRoleId())
        );
    }
}
