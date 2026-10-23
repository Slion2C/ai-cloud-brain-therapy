package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
public class DepartmentDoctorToolService {

    private final RegistrationInternalClient registrationInternalClient;

    public DepartmentDoctorToolService(RegistrationInternalClient registrationInternalClient) {
        this.registrationInternalClient = registrationInternalClient;
    }

    @Tool(description = "Query enabled departments, doctors and doctor specialties")
    public AiToolResult queryDepartmentsAndDoctors(Long departmentId) {
        String arguments = "departmentId=" + value(departmentId);
        if (departmentId != null) {
            var doctors = registrationInternalClient.doctorsByDepartment(departmentId);
            if (doctors == null || doctors.isEmpty()) {
                return AiToolResult.failure("department_doctor_query", arguments, "科室不存在、未启用或暂无可挂号医生");
            }
            String departmentName = value(doctors.get(0).departmentName());
            return AiToolResult.success("department_doctor_query", arguments,
                    departmentName + "：" + doctors.stream()
                            .map(this::doctorSummary)
                            .collect(Collectors.joining("；")));
        }
        var departments = registrationInternalClient.departments();
        String result = departments.stream()
                .map(department -> department.name() + "(" + value(department.description()) + ")")
                .collect(Collectors.joining("；"));
        return AiToolResult.success("department_doctor_query", arguments, result);
    }

    private String doctorSummary(RegistrationInternalClient.DoctorSummary doctor) {
        return doctor.name() + "，" + doctor.title() + "，擅长：" + value(doctor.specialty());
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
