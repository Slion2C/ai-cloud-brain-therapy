package com.cloudbrain.triage.dto;

import com.cloudbrain.doctor.domain.Doctor;

public record RecommendedDoctorResponse(
        Long doctorId,
        String name,
        String title,
        String specialty
) {
    public static RecommendedDoctorResponse of(Doctor doctor) {
        if (doctor == null) {
            return null;
        }
        return new RecommendedDoctorResponse(
                doctor.getId(),
                doctor.getName(),
                doctor.getTitle(),
                doctor.getSpecialty()
        );
    }
}
