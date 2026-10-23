package com.cloudbrain.outpatient.auth;

public record CurrentDoctorContext(
        Long doctorAccountId,
        String username,
        String name,
        String roleId,
        String roleName,
        String departmentName,
        String title,
        Long linkedDoctorId
) {
}
