package com.cloudbrain.registration.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.InternalDoctorRegistrationAccessResponse;
import com.cloudbrain.registration.dto.InternalRegistrationSummary;
import com.cloudbrain.registration.repository.RegistrationRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/registration")
public class InternalRegistrationController {

    private final RegistrationRepository registrationRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;

    public InternalRegistrationController(RegistrationRepository registrationRepository,
                                          DoctorAccountRepository doctorAccountRepository,
                                          DepartmentRepository departmentRepository,
                                          DoctorRepository doctorRepository) {
        this.registrationRepository = registrationRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
    }

    @GetMapping("/{registrationId}")
    @Transactional(readOnly = true)
    public Result<InternalRegistrationSummary> detail(@PathVariable Long registrationId) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        return Result.success(InternalRegistrationSummary.from(registration));
    }

    @GetMapping("/{registrationId}/doctor-access")
    @Transactional(readOnly = true)
    public Result<InternalDoctorRegistrationAccessResponse> doctorAccess(@PathVariable Long registrationId,
                                                                         @RequestParam Long doctorAccountId) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        DoctorAccount account = doctorAccountRepository.findById(doctorAccountId)
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        Long linkedDoctorId = account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId();
        boolean allowed = "doctor".equals(account.getRoleId())
                && linkedDoctorId != null
                && linkedDoctorId.equals(registration.getDoctor().getId());
        return Result.success(new InternalDoctorRegistrationAccessResponse(
                account.getId(),
                linkedDoctorId,
                registration.getId(),
                registration.getPatient().getId(),
                registration.getStatus(),
                allowed,
                allowed ? "OK" : "医生无权处理该挂号"
        ));
    }

    @GetMapping("/patients/{patientId}/doctor-access")
    @Transactional(readOnly = true)
    public Result<InternalDoctorRegistrationAccessResponse> doctorPatientAccess(@PathVariable Long patientId,
                                                                                @RequestParam Long doctorAccountId) {
        DoctorAccount account = doctorAccountRepository.findById(doctorAccountId)
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        Long linkedDoctorId = account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId();
        Registration registration = linkedDoctorId == null ? null : registrationRepository
                .findByDoctorIdAndVisitDateOrderByQueueNoAsc(linkedDoctorId, LocalDate.now())
                .stream()
                .filter(item -> item.getPatient() != null && patientId.equals(item.getPatient().getId()))
                .findFirst()
                .orElse(null);
        boolean allowed = "doctor".equals(account.getRoleId()) && registration != null;
        return Result.success(new InternalDoctorRegistrationAccessResponse(
                account.getId(),
                linkedDoctorId,
                registration == null ? null : registration.getId(),
                patientId,
                registration == null ? null : registration.getStatus(),
                allowed,
                allowed ? "OK" : "医生无权访问该患者上下文"
        ));
    }

    @PostMapping("/{registrationId}/start-visit")
    @Transactional
    public Result<InternalRegistrationSummary> startVisit(@PathVariable Long registrationId,
                                                          @RequestParam Long doctorAccountId) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        DoctorAccount account = doctorAccountRepository.findById(doctorAccountId)
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));
        Long linkedDoctorId = account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId();
        if (!"doctor".equals(account.getRoleId())
                || linkedDoctorId == null
                || !linkedDoctorId.equals(registration.getDoctor().getId())) {
            throw new BusinessException(403, "医生无权处理该挂号");
        }
        if ("COMPLETED".equals(registration.getStatus()) || "CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再开始问诊");
        }
        registration.startVisit();
        return Result.success(InternalRegistrationSummary.from(registrationRepository.save(registration)));
    }

    @GetMapping("/patients/{patientId}/registrations")
    @Transactional(readOnly = true)
    public Result<List<InternalRegistrationSummary>> patientRegistrations(@PathVariable Long patientId) {
        List<InternalRegistrationSummary> registrations = registrationRepository
                .findByPatientIdOrderByCreatedAtDesc(patientId)
                .stream()
                .map(InternalRegistrationSummary::from)
                .toList();
        return Result.success(registrations);
    }

    @GetMapping("/departments")
    @Transactional(readOnly = true)
    public Result<List<DepartmentSummaryResponse>> departments() {
        return Result.success(departmentRepository.findAll().stream()
                .filter(department -> Boolean.TRUE.equals(department.getEnabled()))
                .map(DepartmentSummaryResponse::from)
                .toList());
    }

    @GetMapping("/departments/by-name")
    @Transactional(readOnly = true)
    public Result<DepartmentSummaryResponse> departmentByName(@RequestParam String name) {
        return Result.success(departmentRepository.findByName(name)
                .filter(department -> Boolean.TRUE.equals(department.getEnabled()))
                .map(DepartmentSummaryResponse::from)
                .orElse(null));
    }

    @GetMapping("/departments/{departmentId}/doctors")
    @Transactional(readOnly = true)
    public Result<List<DoctorSummaryResponse>> doctorsByDepartment(@PathVariable Long departmentId) {
        return Result.success(doctorRepository.findByDepartmentIdAndEnabledTrue(departmentId).stream()
                .map(DoctorSummaryResponse::from)
                .toList());
    }

    @GetMapping("/doctors/{doctorId}/queue-estimate")
    @Transactional(readOnly = true)
    public Result<DoctorQueueEstimateResponse> queueEstimate(@PathVariable Long doctorId) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        LocalDate today = LocalDate.now();
        long activeCount = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                doctorId, today, "上午", List.of("PENDING", "CHECKED_IN", "IN_PROGRESS"))
                + registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                doctorId, today, "下午", List.of("PENDING", "CHECKED_IN", "IN_PROGRESS"));
        long todayTotal = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(doctorId, today, "上午")
                + registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(doctorId, today, "下午");
        return Result.success(new DoctorQueueEstimateResponse(
                doctor.getId(),
                doctor.getName(),
                todayTotal,
                activeCount,
                activeCount * 8
        ));
    }

    public record DepartmentSummaryResponse(Long departmentId, String name, String description, Boolean enabled) {
        static DepartmentSummaryResponse from(Department department) {
            return new DepartmentSummaryResponse(
                    department.getId(),
                    department.getName(),
                    department.getDescription(),
                    department.getEnabled()
            );
        }
    }

    public record DoctorSummaryResponse(Long doctorId, Long departmentId, String departmentName, String name,
                                        String title, String specialty, Boolean enabled) {
        static DoctorSummaryResponse from(Doctor doctor) {
            return new DoctorSummaryResponse(
                    doctor.getId(),
                    doctor.getDepartment() == null ? null : doctor.getDepartment().getId(),
                    doctor.getDepartment() == null ? null : doctor.getDepartment().getName(),
                    doctor.getName(),
                    doctor.getTitle(),
                    doctor.getSpecialty(),
                    doctor.getEnabled()
            );
        }
    }

    public record DoctorQueueEstimateResponse(Long doctorId, String doctorName, long todayTotal,
                                              long activeCount, long estimatedWaitMinutes) {
    }
}
