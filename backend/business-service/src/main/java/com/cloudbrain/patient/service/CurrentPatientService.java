package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import org.springframework.stereotype.Service;

@Service
public class CurrentPatientService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final PatientRepository patientRepository;

    public CurrentPatientService(JwtTokenService jwtTokenService, PatientRepository patientRepository) {
        this.jwtTokenService = jwtTokenService;
        this.patientRepository = patientRepository;
    }

    public Patient requirePatient(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.PatientToken patientToken = jwtTokenService.parsePatientToken(token);
        Patient patient = patientRepository.findById(patientToken.patientId())
                .orElseThrow(() -> new BusinessException(401, "患者不存在"));
        if (!Boolean.TRUE.equals(patient.getEnabled())) {
            throw new BusinessException(403, "账号不可用");
        }
        return patient;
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
