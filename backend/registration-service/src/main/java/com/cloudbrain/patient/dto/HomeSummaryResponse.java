package com.cloudbrain.patient.dto;

import com.cloudbrain.registration.dto.RegistrationResponse;

import java.time.LocalDateTime;

/**
 * 患者首页概要响应
 */
public record HomeSummaryResponse(
        String patientName,
        int pendingRegistrationCount,
        LatestRegistrationInfo latestRegistration
) {
    public record LatestRegistrationInfo(
            Long registrationId,
            String departmentName,
            String doctorName,
            String queueNo,
            String status,
            String statusText
    ) {
        public static LatestRegistrationInfo from(RegistrationResponse reg) {
            if (reg == null) return null;
            return new LatestRegistrationInfo(
                    reg.registrationId(),
                    reg.departmentName(),
                    reg.doctorName(),
                    reg.queueNo(),
                    reg.status(),
                    reg.statusLabel()
            );
        }
    }
}
