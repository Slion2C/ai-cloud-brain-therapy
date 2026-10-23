package com.cloudbrain.department.dto;

import com.cloudbrain.department.domain.Department;

public record DepartmentResponse(
        Long departmentId,
        String name,
        String description
) {
    public static DepartmentResponse of(Department department) {
        return new DepartmentResponse(department.getId(), department.getName(), department.getDescription());
    }
}
