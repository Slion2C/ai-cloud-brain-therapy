package com.cloudbrain.registration.dto;

import com.cloudbrain.patient.domain.Patient;

public record DoctorPatientInfoResponse(
        Long patientId,
        String username,
        String name,
        Integer age,
        String gender,
        String phone,
        String allergyHistory,
        String pastHistory,
        String currentMedication
) {

    public static DoctorPatientInfoResponse of(Patient patient) {
        return new DoctorPatientInfoResponse(
                patient.getId(),
                patient.getUsername(),
                patient.getName(),
                patient.getAge(),
                patient.getGender(),
                maskPhone(patient.getPhone()),
                patient.getAllergyHistory(),
                patient.getPastHistory(),
                patient.getCurrentMedication()
        );
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
