package com.cloudbrain.doctor.service;

import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorStatisticsResponse;
import com.cloudbrain.doctor.dto.DoctorWorkbenchResponse;
import com.cloudbrain.doctor.dto.WorkbenchItemResponse;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.repository.TriageResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class DoctorWorkbenchService {

    private final RegistrationRepository registrationRepository;
    private final TriageResultRepository triageResultRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;
    private final ExamOrderRepository examOrderRepository;
    private final LabOrderRepository labOrderRepository;
    private final ExamResultRepository examResultRepository;
    private final LabResultRepository labResultRepository;

    public DoctorWorkbenchService(RegistrationRepository registrationRepository,
                                  TriageResultRepository triageResultRepository,
                                  PrescriptionRepository prescriptionRepository,
                                  PharmacyInventoryRepository pharmacyInventoryRepository,
                                  ExamOrderRepository examOrderRepository,
                                  LabOrderRepository labOrderRepository,
                                  ExamResultRepository examResultRepository,
                                  LabResultRepository labResultRepository) {
        this.registrationRepository = registrationRepository;
        this.triageResultRepository = triageResultRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
        this.examOrderRepository = examOrderRepository;
        this.labOrderRepository = labOrderRepository;
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
    }

    @Transactional(readOnly = true)
    public DoctorStatisticsResponse statistics(String roleId) {
        String role = normalizeRole(roleId);
        return switch (role) {
            case "exam" -> examStatistics(examOrderRepository.findAllByOrderByCreatedAtDesc());
            case "lab" -> labStatistics(labOrderRepository.findAllByOrderByCreatedAtDesc());
            case "pharmacy" -> pharmacyStatistics(
                    prescriptionRepository.findByStatusOrderByCreatedAtDesc("PENDING_DISPENSE"),
                    prescriptionRepository.findByStatusOrderByCreatedAtDesc("DISPENSED"),
                    pharmacyInventoryRepository.findByEnabledTrueOrderByDrugNameAscSpecificationAsc()
            );
            default -> doctorStatistics(List.of());
        };
    }

    @Transactional(readOnly = true)
    public DoctorWorkbenchResponse workbench(DoctorAccount account, String roleId) {
        String role = normalizeRole(roleId);
        if ("doctor".equals(role)) {
            List<Registration> todayRegistrations = todayRegistrations(account);
            return new DoctorWorkbenchResponse(
                    doctorStatistics(todayRegistrations),
                    recentDoctorPatients(todayRegistrations),
                    List.of(),
                    notices(account, role),
                    quickActions(role)
            );
        }
        if ("exam".equals(role)) {
            List<ExamOrder> orders = examOrderRepository.findAllByOrderByCreatedAtDesc();
            return new DoctorWorkbenchResponse(
                    examStatistics(orders),
                    examPendingTasks(orders),
                    List.of(),
                    notices(account, role),
                    quickActions(role)
            );
        }
        if ("lab".equals(role)) {
            List<LabOrder> orders = labOrderRepository.findAllByOrderByCreatedAtDesc();
            return new DoctorWorkbenchResponse(
                    labStatistics(orders),
                    labPendingTasks(orders),
                    List.of(),
                    notices(account, role),
                    quickActions(role)
            );
        }
        List<Prescription> pendingDispense = prescriptionRepository.findByStatusOrderByCreatedAtDesc("PENDING_DISPENSE");
        List<Prescription> dispensed = prescriptionRepository.findByStatusOrderByCreatedAtDesc("DISPENSED");
        List<PharmacyInventory> inventories = pharmacyInventoryRepository.findByEnabledTrueOrderByDrugNameAscSpecificationAsc();
        return new DoctorWorkbenchResponse(
                pharmacyStatistics(pendingDispense, dispensed, inventories),
                pharmacyPendingTasks(pendingDispense, dispensed),
                pharmacyPendingPrescriptions(pendingDispense),
                notices(account, role),
                quickActions(role)
        );
    }

    private String normalizeRole(String roleId) {
        if (roleId == null || roleId.isBlank()) {
            return "doctor";
        }
        return switch (roleId) {
            case "exam", "lab", "pharmacy" -> roleId;
            default -> "doctor";
        };
    }

    private List<Registration> todayRegistrations(DoctorAccount account) {
        if (account.getLinkedDoctor() == null) {
            return List.of();
        }
        return registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(
                account.getLinkedDoctor().getId(), LocalDate.now()
        );
    }

    private DoctorStatisticsResponse doctorStatistics(List<Registration> registrations) {
        int pendingCount = (int) registrations.stream()
                .filter(registration -> "PENDING".equals(registration.getStatus()) || "IN_PROGRESS".equals(registration.getStatus()))
                .count();
        int completedCount = (int) registrations.stream()
                .filter(registration -> "COMPLETED".equals(registration.getStatus()))
                .count();
        int highRiskCount = (int) registrations.stream()
                .filter(registration -> riskLevel(registration).contains("高"))
                .count();
        return new DoctorStatisticsResponse(pendingCount, completedCount, highRiskCount, 0);
    }

    private DoctorStatisticsResponse examStatistics(List<ExamOrder> orders) {
        int pendingCount = (int) orders.stream().filter(order -> isActiveOrder(order.getStatus())).count();
        int completedToday = (int) orders.stream().filter(order -> completedToday(order.getCompletedAt())).count();
        int abnormalCount = (int) orders.stream()
                .filter(order -> ExamOrder.STATUS_COMPLETED.equals(order.getStatus()))
                .filter(order -> examResultRepository.findByExamNo(order.getOrderNo())
                        .map(result -> isAbnormal(result.getAbnormalFlags()))
                        .orElse(false))
                .count();
        return new DoctorStatisticsResponse(pendingCount, completedToday, abnormalCount, 0);
    }

    private DoctorStatisticsResponse labStatistics(List<LabOrder> orders) {
        int pendingCount = (int) orders.stream().filter(order -> isActiveOrder(order.getStatus())).count();
        int completedToday = (int) orders.stream().filter(order -> completedToday(order.getCompletedAt())).count();
        int abnormalCount = (int) orders.stream()
                .filter(order -> LabOrder.STATUS_COMPLETED.equals(order.getStatus()))
                .filter(order -> labResultRepository.findByLabOrderId(order.getId())
                        .map(result -> isAbnormal(result.getAbnormalFlags()))
                        .orElse(false))
                .count();
        return new DoctorStatisticsResponse(pendingCount, completedToday, abnormalCount, 0);
    }

    private boolean isActiveOrder(String status) {
        return ExamOrder.STATUS_PENDING.equals(status) || ExamOrder.STATUS_PROCESSING.equals(status);
    }

    private boolean completedToday(LocalDateTime completedAt) {
        return completedAt != null && completedAt.toLocalDate().equals(LocalDate.now());
    }

    private boolean isAbnormal(String abnormalFlags) {
        if (abnormalFlags == null || abnormalFlags.isBlank()) {
            return false;
        }
        return !abnormalFlags.contains("未见明显异常")
                && !abnormalFlags.contains("正常")
                && !abnormalFlags.contains("无异常");
    }

    private DoctorStatisticsResponse pharmacyStatistics(List<Prescription> pendingDispense,
                                                        List<Prescription> dispensed,
                                                        List<PharmacyInventory> inventories) {
        int lowStockCount = (int) inventories.stream()
                .filter(inventory -> inventory.getStockQuantity() <= inventory.getWarningThreshold())
                .count();
        return new DoctorStatisticsResponse(
                pendingDispense.size(),
                dispensed.size(),
                lowStockCount,
                pendingDispense.size()
        );
    }

    private List<WorkbenchItemResponse> recentDoctorPatients(List<Registration> registrations) {
        return registrations.stream()
                .sorted(Comparator
                        .comparingInt((Registration registration) -> statusWeight(registration.getStatus()))
                        .thenComparing(Registration::getQueueNo, Comparator.nullsLast(String::compareTo)))
                .limit(5)
                .map(registration -> item(
                        registration.getPatient().getName(),
                        patientDescription(registration),
                        statusLabel(registration.getStatus()),
                        statusLevel(registration.getStatus(), riskLevel(registration)),
                        "查看",
                        "/patient-detail?registrationId=" + registration.getId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> examPendingTasks(List<ExamOrder> orders) {
        return orders.stream()
                .filter(order -> isActiveOrder(order.getStatus()))
                .sorted(Comparator
                        .comparingInt((ExamOrder order) -> orderStatusWeight(order.getStatus()))
                        .thenComparing(ExamOrder::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(order -> item(
                        order.getPatient().getName(),
                        order.getExamItem().getName() + "，来自" + order.getDepartment().getName(),
                        orderStatusLabel(order.getStatus(), "检查"),
                        orderStatusLevel(order.getStatus()),
                        ExamOrder.STATUS_PENDING.equals(order.getStatus()) ? "开始检查" : "录入结果",
                        ExamOrder.STATUS_PENDING.equals(order.getStatus())
                                ? "/exam-orders"
                                : "/result-entry?orderId=" + order.getId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> labPendingTasks(List<LabOrder> orders) {
        return orders.stream()
                .filter(order -> isActiveOrder(order.getStatus()))
                .sorted(Comparator
                        .comparingInt((LabOrder order) -> orderStatusWeight(order.getStatus()))
                        .thenComparing(LabOrder::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(order -> item(
                        order.getPatient().getName(),
                        order.getLabItem().getName() + "，样本：" + safeText(order.getLabItem().getSampleType()) + "，来自" + order.getDepartment().getName(),
                        orderStatusLabel(order.getStatus(), "检验"),
                        orderStatusLevel(order.getStatus()),
                        LabOrder.STATUS_PENDING.equals(order.getStatus()) ? "开始检验" : "录入结果",
                        LabOrder.STATUS_PENDING.equals(order.getStatus())
                                ? "/lab-orders"
                                : "/lab-result-entry?orderId=" + order.getId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> pharmacyPendingTasks(List<Prescription> pendingDispense,
                                                             List<Prescription> dispensed) {
        List<WorkbenchItemResponse> items = new java.util.ArrayList<>();
        pendingDispense.stream()
                .limit(3)
                .map(prescription -> item(
                        prescription.getPatient().getName(),
                        "处方 " + prescription.getPrescriptionNo() + " 待发药",
                        "待发药",
                        "warning",
                        "发药",
                        "/pharmacy-dispense"
                ))
                .forEach(items::add);
        dispensed.stream()
                .limit(Math.max(0, 3 - items.size()))
                .map(prescription -> item(
                        prescription.getPatient().getName(),
                        "处方 " + prescription.getPrescriptionNo() + " 可退药",
                        "已发药",
                        "normal",
                        "退药",
                        "/pharmacy-return"
                ))
                .forEach(items::add);
        return items;
    }

    private List<WorkbenchItemResponse> pharmacyPendingPrescriptions(List<Prescription> pendingDispense) {
        return pendingDispense.stream()
                .limit(5)
                .map(prescription -> {
                    String firstDrug = prescription.getItems().stream()
                            .findFirst()
                            .map(this::drugSummary)
                            .orElse("处方待发药");
                    return item(
                            firstDrug,
                            prescription.getPatient().getName() + "，处方 " + prescription.getPrescriptionNo(),
                            "待发药",
                            "warning",
                            "发药",
                            "/pharmacy-dispense"
                    );
                })
                .toList();
    }

    private String drugSummary(PrescriptionItem item) {
        String specification = item.getSpecification() == null || item.getSpecification().isBlank()
                ? ""
                : " " + item.getSpecification();
        return item.getDrugName() + specification;
    }

    private String patientDescription(Registration registration) {
        String gender = registration.getPatient().getGender() == null ? "-" : registration.getPatient().getGender();
        String age = registration.getPatient().getAge() == null ? "-" : registration.getPatient().getAge() + " 岁";
        String symptom = registration.getSymptomDescription() == null || registration.getSymptomDescription().isBlank()
                ? "暂无主诉"
                : registration.getSymptomDescription();
        return gender + "，" + age + "，排队号 " + registration.getQueueNo() + "，" + symptom;
    }

    private String riskLevel(Registration registration) {
        Optional<TriageResult> triageResult = triageResultRepository.findTopByPatientIdAndStatusOrderByCreatedAtDesc(
                registration.getPatient().getId(), "CONFIRMED"
        );
        return triageResult.map(TriageResult::getRiskLevel).orElse("");
    }

    private int statusWeight(String status) {
        return switch (status == null ? "" : status) {
            case "IN_PROGRESS" -> 0;
            case "PENDING" -> 1;
            case "COMPLETED" -> 2;
            case "CANCELLED" -> 3;
            default -> 4;
        };
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待就诊";
            case "IN_PROGRESS" -> "就诊中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private String statusLevel(String status, String riskLevel) {
        if (riskLevel != null && riskLevel.contains("高")) {
            return "danger";
        }
        return switch (status == null ? "" : status) {
            case "PENDING" -> "warning";
            case "IN_PROGRESS" -> "normal";
            case "COMPLETED" -> "success";
            case "CANCELLED" -> "default";
            default -> "normal";
        };
    }

    private int orderStatusWeight(String status) {
        return switch (status == null ? "" : status) {
            case "PROCESSING" -> 0;
            case "PENDING" -> 1;
            case "COMPLETED" -> 2;
            case "CANCELLED" -> 3;
            default -> 4;
        };
    }

    private String orderStatusLabel(String status, String typeName) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待" + typeName;
            case "PROCESSING" -> typeName + "中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private String orderStatusLevel(String status) {
        return switch (status == null ? "" : status) {
            case "PROCESSING" -> "normal";
            case "PENDING" -> "warning";
            case "COMPLETED" -> "success";
            case "CANCELLED" -> "default";
            default -> "normal";
        };
    }

    private List<WorkbenchItemResponse> notices(DoctorAccount account, String role) {
        String roleName = switch (role) {
            case "exam" -> "检查医生";
            case "lab" -> "检验医生";
            case "pharmacy" -> "药房管理员";
            default -> "门诊医生";
        };
        return List.of(
                item("欢迎，" + account.getName(), "当前以 " + roleName + " 身份查看工作台", "系统", "normal", "", ""),
                item("今日任务", "请按角色处理待办任务并及时确认结果", "待处理", "warning", "查看", "/dashboard")
        );
    }

    private List<WorkbenchItemResponse> quickActions(String role) {
        return switch (role) {
            case "exam" -> List.of(
                    item("检查申请处理", "查看待处理检查申请", "", "normal", "进入", "/exam-orders"),
                    item("检查申请总览", "查看检查申请状态和处理入口", "", "normal", "进入", "/exam-orders")
            );
            case "lab" -> List.of(
                    item("检验申请处理", "查看待处理检验申请", "", "normal", "进入", "/lab-orders"),
                    item("检验申请总览", "查看检验申请状态和处理入口", "", "normal", "进入", "/lab-orders")
            );
            case "pharmacy" -> List.of(
                    item("药房发药", "处理待发药处方", "", "normal", "进入", "/pharmacy-dispense"),
                    item("药库管理", "查看库存提醒", "", "normal", "进入", "/pharmacy-inventory")
            );
            default -> List.of(
                    item("患者列表", "查看今日挂号患者", "", "normal", "进入", "/patient-list"),
                    item("门诊确认", "确认并结束本次门诊", "", "normal", "进入", "/outpatient-confirm")
            );
        };
    }

    private String safeText(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private WorkbenchItemResponse item(String title,
                                       String description,
                                       String status,
                                       String level,
                                       String actionText,
                                       String targetPath) {
        return new WorkbenchItemResponse(title, description, status, level, actionText, targetPath);
    }
}
