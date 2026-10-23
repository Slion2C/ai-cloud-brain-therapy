package com.cloudbrain.department.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.department.dto.DepartmentResponse;
import com.cloudbrain.department.repository.DepartmentRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/department")
public class DepartmentController {

    private final DepartmentRepository departmentRepository;

    public DepartmentController(DepartmentRepository departmentRepository) {
        this.departmentRepository = departmentRepository;
    }

    @GetMapping("/list")
    public Result<List<DepartmentResponse>> list() {
        List<DepartmentResponse> departments = departmentRepository.findAll().stream()
                .filter(department -> Boolean.TRUE.equals(department.getEnabled()))
                .sorted(Comparator.comparing(department -> department.getId()))
                .map(DepartmentResponse::of)
                .toList();
        return Result.success(departments);
    }
}
