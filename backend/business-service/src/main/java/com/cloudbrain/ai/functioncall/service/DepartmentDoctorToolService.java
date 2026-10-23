package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class DepartmentDoctorToolService {

    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;

    public DepartmentDoctorToolService(DepartmentRepository departmentRepository,
                                       DoctorRepository doctorRepository) {
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
    }

    @Tool(description = "Query enabled departments, doctors and doctor specialties")
    public AiToolResult queryDepartmentsAndDoctors(Long departmentId) {
        String arguments = "departmentId=" + value(departmentId);
        if (departmentId != null) {
            Department department = departmentRepository.findById(departmentId).orElse(null);
            if (department == null || !Boolean.TRUE.equals(department.getEnabled())) {
                return AiToolResult.failure("department_doctor_query", arguments, "科室不存在或未启用");
            }
            List<Doctor> doctors = doctorRepository.findByDepartmentIdAndEnabledTrue(departmentId);
            return AiToolResult.success("department_doctor_query", arguments,
                    department.getName() + "：" + doctors.stream()
                            .map(this::doctorSummary)
                            .collect(Collectors.joining("；")));
        }
        List<Department> departments = departmentRepository.findAll().stream()
                .filter(department -> Boolean.TRUE.equals(department.getEnabled()))
                .toList();
        String result = departments.stream()
                .map(department -> department.getName() + "(" + value(department.getDescription()) + ")")
                .collect(Collectors.joining("；"));
        return AiToolResult.success("department_doctor_query", arguments, result);
    }

    private String doctorSummary(Doctor doctor) {
        return doctor.getName() + "，" + doctor.getTitle() + "，擅长：" + value(doctor.getSpecialty());
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
