package com.cloudbrain.patient.dto;

import com.cloudbrain.patient.domain.Patient;

public record PatientProfile(
        Long patientId,
        String username,
        String name,
        String phone,
        String role
) {
    public static PatientProfile from(Patient patient) {
        return new PatientProfile(patient.getId(), patient.getUsername(), patient.getName(), maskPhone(patient.getPhone()), "PATIENT");
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
