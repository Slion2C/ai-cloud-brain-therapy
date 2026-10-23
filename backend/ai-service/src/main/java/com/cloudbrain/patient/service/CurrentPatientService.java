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
        JwtTokenService.PatientToken patientToken = jwtTokenService.parsePatientToken(extractToken(authorization));
        AuthInternalClient.PatientSummary patient = authInternalClient.patient(patientToken.patientId());
        if (patient == null || !Boolean.TRUE.equals(patient.enabled())) {
            throw new BusinessException(403, "患者账号不可用");
        }
        if (!patient.profileCompleted()) {
            throw new BusinessException(409, "请先完善患者信息后再进行就诊操作");
        }
        // The auth lookup runs before the controller enters the service
        // transaction. Returning a lazy reference here therefore leaves the
        // proxy detached when AI consultation code reads basic patient fields
        // such as name and phone. Load the entity while resolving the token so
        // callers receive an initialized, detached snapshot instead.
        Patient resolved = entityManager.find(Patient.class, patient.patientId());
        if (resolved == null || !Boolean.TRUE.equals(resolved.getEnabled())) {
            throw new BusinessException(403, "患者账号不可用");
        }
        return resolved;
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
