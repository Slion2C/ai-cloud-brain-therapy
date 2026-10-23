package com.cloudbrain.patient.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.dto.HomeSummaryResponse;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.repository.RegistrationRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import org.springframework.transaction.annotation.Transactional;

/**
 * 患者首页概要接口
 * 通过 JWT 中的 tokenSubject（患者 ID）直接查询本地数据库，不依赖内部 RPC 调用
 */
@RestController
@RequestMapping("/api/patient/home")
public class PatientProfileController {

    private final EntityManager entityManager;
    private final RegistrationRepository registrationRepository;

    public PatientProfileController(EntityManager entityManager,
                                    RegistrationRepository registrationRepository) {
        this.entityManager = entityManager;
        this.registrationRepository = registrationRepository;
    }

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public Result<HomeSummaryResponse> getHomeSummary(HttpServletRequest request) {
        // 从 JwtAuthenticationFilter 注入的请求属性获取患者 ID
        String subject = (String) request.getAttribute("tokenSubject");
        if (subject == null) {
            return Result.fail(401, "未登录或 Token 无效");
        }

        Long patientId;
        try {
            patientId = Long.parseLong(subject);
        } catch (NumberFormatException e) {
            return Result.fail(401, "Token 无效");
        }

        Patient patient = entityManager.find(Patient.class, patientId);
        if (patient == null) {
            return Result.fail(401, "患者不存在");
        }

        List<Registration> registrations = registrationRepository
                .findByPatientIdOrderByCreatedAtDesc(patient.getId());

        long pendingCount = registrations.stream()
                .filter(r -> "PENDING".equals(r.getStatus()))
                .filter(r -> !r.getVisitDate().isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai"))))
                .count();

        Registration latest = registrations.stream()
                .filter(r -> "PENDING".equals(r.getStatus()) || "IN_PROGRESS".equals(r.getStatus()))
                .filter(r -> !r.getVisitDate().isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai"))))
                .min(Comparator.comparing(Registration::getVisitDate).thenComparing(Registration::getTimeSlot))
                .orElse(null);

        RegistrationResponse latestReg = latest != null ? RegistrationResponse.of(latest) : null;

        HomeSummaryResponse summary = new HomeSummaryResponse(
                patient.getName(),
                (int) pendingCount,
                HomeSummaryResponse.LatestRegistrationInfo.from(latestReg)
        );

        return Result.success(summary);
    }
}
