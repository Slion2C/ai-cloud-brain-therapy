package com.cloudbrain.outpatient.auth;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import org.springframework.stereotype.Service;

@Service
public class OutpatientCurrentUserService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final AuthInternalClient authInternalClient;

    public OutpatientCurrentUserService(JwtTokenService jwtTokenService,
                                        AuthInternalClient authInternalClient) {
        this.jwtTokenService = jwtTokenService;
        this.authInternalClient = authInternalClient;
    }

    public CurrentPatientContext requirePatient(String authorization) {
        JwtTokenService.PatientToken token = jwtTokenService.parsePatientToken(extractToken(authorization));
        AuthInternalClient.PatientSummary patient = authInternalClient.patient(token.patientId());
        if (patient == null || !Boolean.TRUE.equals(patient.enabled())) {
            throw new BusinessException(403, "患者账号不可用");
        }
        return new CurrentPatientContext(
                patient.patientId(),
                patient.username(),
                patient.name(),
                patient.age(),
                patient.gender(),
                patient.phone(),
                patient.allergyHistory(),
                patient.pastHistory(),
                patient.currentMedication()
        );
    }

    public CurrentDoctorContext requireDoctor(String authorization) {
        JwtTokenService.DoctorToken token = jwtTokenService.parseDoctorToken(extractToken(authorization));
        AuthInternalClient.DoctorAccountSummary account = authInternalClient.doctorAccount(token.doctorAccountId());
        if (account == null || !Boolean.TRUE.equals(account.enabled())) {
            throw new BusinessException(403, "医生账号不可用");
        }
        return new CurrentDoctorContext(
                account.doctorAccountId(),
                account.username(),
                account.name(),
                account.roleId(),
                account.roleName(),
                account.departmentName(),
                account.title(),
                account.linkedDoctorId()
        );
    }

    public String role(String authorization) {
        return jwtTokenService.parseAnyToken(extractToken(authorization)).get("role",String.class);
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
