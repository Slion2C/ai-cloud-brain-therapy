package com.cloudbrain.triage.service;

import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DepartmentSummary;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DoctorQueueEstimate;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DoctorSummary;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * 把 LLM 生成的科室名解析为真实 Department，并按医生负载挑出建议医生。
 *
 * 算法：
 *   科室：精确匹配 → contains 双向匹配 → RAG 命中科室 → 全科医学科兜底 → 列表首项
 *   医生：activeCount ↑ → estimatedWait ↑ → titleRank ↓ → id ↓
 */
@Service
public class TriageDepartmentDoctorResolver {

    private static final Logger log = LoggerFactory.getLogger(TriageDepartmentDoctorResolver.class);
    private static final String FALLBACK_DEPARTMENT = "全科医学科";

    private final RegistrationInternalClient registrationInternalClient;
    private final EntityManager entityManager;

    public TriageDepartmentDoctorResolver(RegistrationInternalClient registrationInternalClient,
                                          EntityManager entityManager) {
        this.registrationInternalClient = registrationInternalClient;
        this.entityManager = entityManager;
    }

    public List<DepartmentSummary> fetchEnabledDepartments() {
        try {
            return registrationInternalClient.departments().stream()
                    .filter(d -> Boolean.TRUE.equals(d.enabled()))
                    .filter(d -> d.name() != null && !d.name().isBlank())
                    .toList();
        } catch (Exception exception) {
            log.warn("[TriageResolver] 获取科室列表失败：{}", com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
            return List.of();
        }
    }

    public Resolution resolve(String suggestedDepartmentName,
                              List<DepartmentSummary> allDepartments,
                              List<RagKnowledgeHit> ragHits) {
        if (allDepartments == null || allDepartments.isEmpty()) {
            log.warn("[TriageResolver] 科室白名单为空，跳过解析");
            return Resolution.empty();
        }
        DepartmentSummary dept = matchDepartment(suggestedDepartmentName, allDepartments, ragHits);
        if (dept == null) {
            return Resolution.empty();
        }
        Department departmentRef = entityManager.getReference(Department.class, dept.departmentId());
        DoctorPick pick = pickBestDoctor(dept.departmentId());
        if (pick == null) {
            return new Resolution(departmentRef, dept.departmentId(), dept.name(), null, null, null);
        }
        Doctor doctorRef = entityManager.getReference(Doctor.class, pick.doctor.doctorId());
        return new Resolution(departmentRef, dept.departmentId(), dept.name(),
                doctorRef, pick.doctor.doctorId(), pick.doctor.name());
    }

    private DepartmentSummary matchDepartment(String suggested,
                                              List<DepartmentSummary> all,
                                              List<RagKnowledgeHit> ragHits) {
        if (suggested != null && !suggested.isBlank()) {
            String candidate = suggested.trim();
            for (DepartmentSummary d : all) {
                if (candidate.equals(d.name())) {
                    return d;
                }
            }
            for (DepartmentSummary d : all) {
                String name = d.name();
                if (name != null && (name.contains(candidate) || candidate.contains(name))) {
                    return d;
                }
            }
        }
        if (ragHits != null) {
            for (RagKnowledgeHit hit : ragHits) {
                String hitName = hit.departmentName();
                if (hitName == null) continue;
                for (DepartmentSummary d : all) {
                    if (hitName.equals(d.name())) {
                        return d;
                    }
                }
            }
        }
        for (DepartmentSummary d : all) {
            if (FALLBACK_DEPARTMENT.equals(d.name())) {
                return d;
            }
        }
        return all.get(0);
    }

    private DoctorPick pickBestDoctor(Long departmentId) {
        List<DoctorSummary> candidates;
        try {
            candidates = registrationInternalClient.doctorsByDepartment(departmentId);
        } catch (Exception exception) {
            log.warn("[TriageResolver] 获取医生列表失败 deptId={}: {}", departmentId, com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
            return null;
        }
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        List<DoctorSummary> enabled = candidates.stream()
                .filter(d -> Boolean.TRUE.equals(d.enabled()))
                .toList();
        if (enabled.isEmpty()) {
            return null;
        }
        // 负载越低越优；titleRank 用负值实现 DESC（主任 3 > 副主任 2 > 主治 1 > 其他 0）
        return enabled.stream()
                .map(this::score)
                .min(Comparator
                        .comparingLong(DoctorPick::activeCount)
                        .thenComparingLong(DoctorPick::estimatedWaitMinutes)
                        .thenComparingInt((DoctorPick p) -> -titleRank(p.doctor().title()))
                        .thenComparingLong(p -> p.doctor().doctorId()))
                .orElse(null);
    }

    private DoctorPick score(DoctorSummary doctor) {
        try {
            DoctorQueueEstimate queue = registrationInternalClient.queueEstimate(doctor.doctorId());
            if (queue == null) {
                return new DoctorPick(doctor, Long.MAX_VALUE, Long.MAX_VALUE);
            }
            return new DoctorPick(doctor, queue.activeCount(), queue.estimatedWaitMinutes());
        } catch (Exception exception) {
            log.debug("[TriageResolver] queueEstimate 失败 doctorId={}: {}", doctor.doctorId(), com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
            return new DoctorPick(doctor, Long.MAX_VALUE, Long.MAX_VALUE);
        }
    }

    private int titleRank(String title) {
        if (title == null) return 0;
        if (title.contains("主任医师") && !title.contains("副主任医师")) return 3;
        if (title.contains("副主任医师")) return 2;
        if (title.contains("主治医师")) return 1;
        return 0;
    }

    private record DoctorPick(DoctorSummary doctor, long activeCount, long estimatedWaitMinutes) {}

    public record Resolution(
            Department department,
            Long departmentId,
            String departmentName,
            Doctor doctor,
            Long doctorId,
            String doctorName) {
        public static Resolution empty() {
            return new Resolution(null, null, null, null, null, null);
        }
    }
}
