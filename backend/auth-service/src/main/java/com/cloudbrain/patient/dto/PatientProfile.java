package com.cloudbrain.patient.dto;

import com.cloudbrain.patient.domain.Patient;

import java.time.LocalDateTime;

public record PatientProfile(
        Long patientId,
        String username,
        String name,
        String phone,
        String role,
        Integer age,
        String gender,
        String allergyHistory,
        String pastHistory,
        String currentMedication,
        LocalDateTime updatedAt
) {
    public PatientProfile(Long patientId, String username, String name, String phone, String role) {
        this(patientId, username, name, phone, role, null, null, null, null, null, null);
    }

    public static PatientProfile from(Patient patient) {
        return from(patient, true);
    }

    public static PatientProfile fromFull(Patient patient) {
        return from(patient, false);
    }

    private static PatientProfile from(Patient patient, boolean maskPhone) {
        return new PatientProfile(
                patient.getId(),
                patient.getUsername(),
                patient.getName(),
                maskPhone ? maskPhone(patient.getPhone()) : patient.getPhone(),
                "PATIENT",
                patient.getAge(),
                patient.getGender(),
                patient.getAllergyHistory(),
                patient.getPastHistory(),
                patient.getCurrentMedication(),
                patient.getUpdatedAt()
        );
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
