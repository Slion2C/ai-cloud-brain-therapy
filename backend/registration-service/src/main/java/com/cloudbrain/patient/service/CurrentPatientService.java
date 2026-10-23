package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.patient.domain.Patient;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

@Service
public class CurrentPatientService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;
    private final EntityManager entityManager;

    public CurrentPatientService(JwtTokenService jwtTokenService,
                                 AuthInternalClient authInternalClient,
                                 EntityManager entityManager) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
        this.entityManager = entityManager;
    }

    public Patient requirePatient(String authorization) {
        String token = extractToken(authorization);
        JwtTokenService.PatientToken patientToken = jwtTokenService.parsePatientToken(token);
        AuthInternalClient.PatientSummary patientSummary;
        try {
            patientSummary = authInternalClient.patient(patientToken.patientId());
        } catch (RuntimeException exception) {
            throw new BusinessException(401, "患者不存在");
        }
        if (patientSummary == null) {
            throw new BusinessException(401, "患者不存在");
        }
        if (!Boolean.TRUE.equals(patientSummary.enabled())) {
            throw new BusinessException(403, "账号不可用");
        }
        if (!patientSummary.profileCompleted()) {
            throw new BusinessException(409, "请先完善患者信息后再进行就诊操作");
        }
        Patient patient = entityManager.find(Patient.class, patientToken.patientId());
        if (patient == null) {
            throw new BusinessException(401, "患者不存在");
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
