package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorAccountResponse;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorAuthService {

    private final DoctorAccountRepository doctorAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RbacService rbacService;

    public DoctorAuthService(DoctorAccountRepository doctorAccountRepository,
                             PasswordEncoder passwordEncoder,
                             JwtTokenService jwtTokenService,
                             RbacService rbacService) {
        this.doctorAccountRepository = doctorAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.rbacService = rbacService;
    }

    @Transactional(readOnly = true)
    public DoctorLoginResponse login(DoctorLoginRequest request) {
        DoctorAccount account = doctorAccountRepository.findByUsername(request.username())
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        if (!Boolean.TRUE.equals(account.getEnabled())) {
            throw new BusinessException(403, "医生账号不可用");
        }
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new BusinessException(400, "账号或密码错误");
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
