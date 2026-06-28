package com.cloudbrain.auth.controller;

import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.auth.dto.InternalAdminAccountSummary;
import com.cloudbrain.auth.dto.InternalDoctorAccountSummary;
import com.cloudbrain.auth.dto.InternalPatientSummary;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/internal/admin")
public class InternalAdminAuthController {

    private static final Map<String, String> DOCTOR_ROLE_NAMES = Map.of(
            "doctor", "门诊医生",
            "exam", "检查医生",
            "lab", "检验医生",
            "pharmacy", "药房管理员"
    );

    private final PatientRepository patientRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final DoctorRepository doctorRepository;
    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public InternalAdminAuthController(PatientRepository patientRepository,
                                       DoctorAccountRepository doctorAccountRepository,
                                       DoctorRepository doctorRepository,
                                       AdminAccountRepository adminAccountRepository,
                                       PasswordEncoder passwordEncoder) {
        this.patientRepository = patientRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.doctorRepository = doctorRepository;
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/patients")
    public Result<List<InternalPatientSummary>> patients() {
        return Result.success(patientRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(InternalPatientSummary::from)
                .toList());
    }

    @PostMapping("/patients/save")
    public Result<InternalPatientSummary> savePatient(@RequestBody PatientSaveRequest request) {
        String username = normalizeRequired(request.username(), "患者账号不能为空");
        String name = normalizeRequired(request.name(), "患者姓名不能为空");
        String phone = normalizeRequired(request.phone(), "患者手机号不能为空");
        Integer age = request.age();
        if (age != null && (age < 0 || age > 120)) {
            throw new BusinessException(400, "患者年龄必须在 0 到 120 之间");
        }

        Patient patient;
        if (request.patientId() == null) {
            if (patientRepository.existsByUsername(username)) {
                throw new BusinessException(400, "患者账号已存在");
            }
            String password = normalizeRequired(request.password(), "新建患者账号必须填写密码");
            patient = new Patient(username, passwordEncoder.encode(password), name, phone);
        } else {
            patient = patientRepository.findById(request.patientId())
                    .orElseThrow(() -> new BusinessException(404, "患者账号不存在"));
            patientRepository.findByUsername(username)
                    .filter(existing -> !existing.getId().equals(request.patientId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "患者账号已存在");
                    });
            if (!patient.getUsername().equals(username)) {
                throw new BusinessException(400, "患者账号用户名不允许修改");
            }
            String password = normalizeOptional(request.password());
            if (password != null && !password.isBlank()) {
                patient.updatePassword(passwordEncoder.encode(password));
            }
        }
        patient.updateProfile(name, age, normalizeOptional(request.gender()), phone,
                normalizeOptional(request.allergyHistory()), normalizeOptional(request.pastHistory()),
                normalizeOptional(request.currentMedication()));
        return Result.success(InternalPatientSummary.from(patientRepository.save(patient)));
    }

    @PostMapping("/patients/status")
    public Result<InternalPatientSummary> updatePatientStatus(@RequestBody PatientStatusRequest request) {
        if (request.patientId() == null) {
            throw new BusinessException(400, "患者账号 ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        Patient patient = patientRepository.findById(request.patientId())
                .orElseThrow(() -> new BusinessException(404, "患者账号不存在"));
        patient.setEnabled(request.enabled());
        return Result.success(InternalPatientSummary.from(patientRepository.save(patient)));
    }

    @GetMapping("/doctor-accounts")
    public Result<List<InternalDoctorAccountSummary>> doctorAccounts() {
        return Result.success(doctorAccountRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(InternalDoctorAccountSummary::from)
                .toList());
    }

    @PostMapping("/doctor-accounts/save")
    public Result<InternalDoctorAccountSummary> saveDoctorAccount(@RequestBody DoctorAccountSaveRequest request) {
        String username = normalizeRequired(request.username(), "医生账号不能为空");
        String name = normalizeRequired(request.name(), "医生姓名不能为空");
        String roleId = normalizeRequired(request.roleId(), "医生角色不能为空");
        String roleName = normalizeOptional(request.roleName());
        if (roleName == null || roleName.isBlank()) {
            roleName = DOCTOR_ROLE_NAMES.get(roleId);
        }
        if (roleName == null || roleName.isBlank()) {
            throw new BusinessException(400, "医生角色不合法");
        }
        Doctor linkedDoctor = linkedDoctor(request.linkedDoctorId());

        DoctorAccount account;
        if (request.doctorAccountId() == null) {
            if (doctorAccountRepository.existsByUsername(username)) {
                throw new BusinessException(400, "医生账号已存在");
            }
            String password = normalizeRequired(request.password(), "新建医生账号必须填写密码");
            account = new DoctorAccount(username, passwordEncoder.encode(password), name, roleId, roleName,
                    normalizeOptional(request.departmentName()), normalizeOptional(request.title()), linkedDoctor);
        } else {
            account = doctorAccountRepository.findById(request.doctorAccountId())
                    .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
            doctorAccountRepository.findByUsername(username)
                    .filter(existing -> !existing.getId().equals(request.doctorAccountId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "医生账号已存在");
                    });
            if (!account.getUsername().equals(username)) {
                throw new BusinessException(400, "医生账号用户名不允许修改");
            }
            account.updateProfile(name, roleId, roleName, normalizeOptional(request.departmentName()),
                    normalizeOptional(request.title()), linkedDoctor);
            String password = normalizeOptional(request.password());
            if (password != null && !password.isBlank()) {
                account.updatePassword(passwordEncoder.encode(password));
            }
        }
        return Result.success(InternalDoctorAccountSummary.from(doctorAccountRepository.save(account)));
    }

    @PostMapping("/doctor-accounts/status")
    public Result<InternalDoctorAccountSummary> updateDoctorAccountStatus(@RequestBody DoctorAccountStatusRequest request) {
        if (request.doctorAccountId() == null) {
            throw new BusinessException(400, "医生账号 ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        DoctorAccount account = doctorAccountRepository.findById(request.doctorAccountId())
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        account.setEnabled(request.enabled());
        return Result.success(InternalDoctorAccountSummary.from(doctorAccountRepository.save(account)));
    }

    @GetMapping("/admin-accounts")
    public Result<List<InternalAdminAccountSummary>> adminAccounts() {
        return Result.success(adminAccountRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(InternalAdminAccountSummary::from)
                .toList());
    }

    private Doctor linkedDoctor(Long linkedDoctorId) {
        if (linkedDoctorId == null) {
            return null;
        }
        return doctorRepository.findById(linkedDoctorId)
                .orElseThrow(() -> new BusinessException(404, "关联医生不存在"));
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        return value == null ? null : value.trim();
    }

    public record PatientSaveRequest(Long patientId,
                                     String username,
                                     String password,
                                     String name,
                                     String phone,
                                     Integer age,
                                     String gender,
                                     String allergyHistory,
                                     String pastHistory,
                                     String currentMedication) {
    }

    public record PatientStatusRequest(Long patientId, Boolean enabled) {
    }

    public record DoctorAccountSaveRequest(Long doctorAccountId,
                                           String username,
                                           String password,
                                           String name,
                                           String roleId,
                                           String roleName,
                                           String departmentName,
                                           String title,
                                           Long linkedDoctorId) {
    }

    public record DoctorAccountStatusRequest(Long doctorAccountId, Boolean enabled) {
    }
}
