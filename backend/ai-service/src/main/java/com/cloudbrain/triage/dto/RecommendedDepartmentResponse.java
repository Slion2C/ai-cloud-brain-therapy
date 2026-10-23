package com.cloudbrain.triage.dto;

import com.cloudbrain.department.domain.Department;

public record RecommendedDepartmentResponse(
        Long departmentId,
        String name
) {
    public static RecommendedDepartmentResponse of(Department department) {
        if (department == null) {
            return null;
        }
        return new RecommendedDepartmentResponse(department.getId(), department.getName());
    }
}
