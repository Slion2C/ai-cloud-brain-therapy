package com.cloudbrain.doctor.dto;

import com.cloudbrain.doctor.domain.Doctor;

public record DoctorResponse(
        Long doctorId,
        Long departmentId,
        String departmentName,
        String name,
        String title,
        String specialty
) {
    public static DoctorResponse of(Doctor doctor) {
        return new DoctorResponse(
                doctor.getId(),
                doctor.getDepartment().getId(),
                doctor.getDepartment().getName(),
                doctor.getName(),
                doctor.getTitle(),
                doctor.getSpecialty()
        );
    }
}
