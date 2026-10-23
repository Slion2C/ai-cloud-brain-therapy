package com.cloudbrain.auth.controller;

import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.dto.InternalAdminAccountSummary;
import com.cloudbrain.auth.dto.InternalDoctorAccountSummary;
import com.cloudbrain.auth.dto.InternalPatientSummary;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/auth")
public class InternalAuthLookupController {

    private final PatientRepository patientRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final AdminAccountRepository adminAccountRepository;

    public InternalAuthLookupController(PatientRepository patientRepository,
                                        DoctorAccountRepository doctorAccountRepository,
                                        AdminAccountRepository adminAccountRepository) {
        this.patientRepository = patientRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.adminAccountRepository = adminAccountRepository;
    }

    @GetMapping("/patients/{patientId}")
    public Result<InternalPatientSummary> patient(@PathVariable Long patientId) {
        return Result.success(InternalPatientSummary.from(patientRepository.findById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"))));
    }

    @GetMapping("/doctor-accounts/{doctorAccountId}")
    public Result<InternalDoctorAccountSummary> doctorAccount(@PathVariable Long doctorAccountId) {
        return Result.success(InternalDoctorAccountSummary.from(doctorAccountRepository.findById(doctorAccountId)
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"))));
    }

    @GetMapping("/admin-accounts/{adminAccountId}")
    public Result<InternalAdminAccountSummary> adminAccount(@PathVariable Long adminAccountId) {
        return Result.success(InternalAdminAccountSummary.from(adminAccountRepository.findById(adminAccountId)
                .orElseThrow(() -> new BusinessException(404, "管理员账号不存在"))));
    }
}
