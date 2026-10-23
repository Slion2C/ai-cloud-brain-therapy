package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import org.springframework.stereotype.Service;

@Service
public class CurrentDoctorService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final DoctorAccountRepository doctorAccountRepository;

    public CurrentDoctorService(JwtTokenService jwtTokenService,
                                DoctorAccountRepository doctorAccountRepository) {
        this.jwtTokenService = jwtTokenService;
        this.doctorAccountRepository = doctorAccountRepository;
    }

    public DoctorAccount requireDoctor(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.DoctorToken doctorToken = jwtTokenService.parseDoctorToken(token);
        DoctorAccount account = doctorAccountRepository.findById(doctorToken.doctorAccountId())
                .orElseThrow(() -> new BusinessException(401, "医生账号不存在"));
        if (!Boolean.TRUE.equals(account.getEnabled())) {
            throw new BusinessException(403, "医生账号不可用");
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
