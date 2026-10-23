package com.cloudbrain.doctor.service;

import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorStatisticsResponse;
import com.cloudbrain.doctor.dto.DoctorWorkbenchResponse;
import com.cloudbrain.doctor.dto.WorkbenchItemResponse;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
public class DoctorWorkbenchService {

    private final RegistrationRepository registrationRepository;
    private final InspectionInternalClient inspectionInternalClient;
    private final PrescriptionInternalClient prescriptionInternalClient;

    public DoctorWorkbenchService(RegistrationRepository registrationRepository,
                                  InspectionInternalClient inspectionInternalClient,
                                  PrescriptionInternalClient prescriptionInternalClient) {
        this.registrationRepository = registrationRepository;
        this.inspectionInternalClient = inspectionInternalClient;
        this.prescriptionInternalClient = prescriptionInternalClient;
    }

    @Transactional(readOnly = true)
    public DoctorStatisticsResponse statistics(DoctorAccount account, String roleId) {
        // The account role is authoritative. Never let a query parameter switch
        // an exam/lab/pharmacy account into the outpatient queue.
        String role = accountRole(account);
        return switch (role) {
            case "exam" -> examStatistics(activeExamOrders(100));
            case "lab" -> labStatistics(activeLabOrders(100));
            case "pharmacy" -> pharmacyStatistics(pendingDispensePrescriptions(100), pharmacyInventoryStats());
            case "doctor" -> doctorStatistics(todayRegistrations(account));
            default -> emptyStatistics();
        };
    }

    @Transactional(readOnly = true)
    public DoctorWorkbenchResponse workbench(DoctorAccount account, String roleId) {
        // The account role is authoritative for the same reason as above.
        String role = accountRole(account);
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
            List<InspectionInternalClient.OrderSummary> orders = activeExamOrders(5);
            return new DoctorWorkbenchResponse(
                    examStatistics(orders),
                    examPendingTasks(orders, "检查"),
                    List.of(),
                    notices(account, role),
                    quickActions(role)
            );
        }
        if ("lab".equals(role)) {
            List<InspectionInternalClient.OrderSummary> orders = activeLabOrders(5);
            return new DoctorWorkbenchResponse(
                    labStatistics(orders),
                    labPendingTasks(orders),
                    List.of(),
                    notices(account, role),
                    quickActions(role)
            );
        }
        if (!"pharmacy".equals(role)) {
            return new DoctorWorkbenchResponse(
                    emptyStatistics(),
                    List.of(),
                    List.of(),
                    notices(account, role),
                    List.of()
            );
        }
        List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispense = pendingDispensePrescriptions(5);
        PrescriptionInternalClient.PharmacyInventoryStats inventoryStats = pharmacyInventoryStats();
        return new DoctorWorkbenchResponse(
                pharmacyStatistics(pendingDispense, inventoryStats),
                pharmacyPendingTasks(pendingDispense),
                pharmacyPendingPrescriptions(pendingDispense),
                notices(account, role),
                quickActions(role)
        );
    }

    private String accountRole(DoctorAccount account) {
        if (account == null) {
            return "unknown";
        }
        String roleId = account.getRoleId();
        if (roleId == null || roleId.isBlank()) {
            return "unknown";
        }
        return switch (roleId) {
            case "doctor", "exam", "lab", "pharmacy" -> account.getRoleId();
            default -> "unknown";
        };
    }

    private DoctorStatisticsResponse emptyStatistics() {
        return new DoctorStatisticsResponse(0, 0, 0, 0);
    }

    private List<Registration> todayRegistrations(DoctorAccount account) {
        if (account.getLinkedDoctor() == null) {
            return List.of();
        }
        return registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(
                account.getLinkedDoctor().getId(), LocalDate.now()
        );
    }

    private List<InspectionInternalClient.OrderSummary> activeExamOrders(int limit) {
        try {
            return inspectionInternalClient.activeExamOrders(limit);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<InspectionInternalClient.OrderSummary> activeLabOrders(int limit) {
        try {
            return inspectionInternalClient.activeLabOrders(limit);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispensePrescriptions(int limit) {
        try {
            return prescriptionInternalClient.pendingDispensePrescriptions(limit);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private PrescriptionInternalClient.PharmacyInventoryStats pharmacyInventoryStats() {
        try {
            return prescriptionInternalClient.pharmacyInventoryStats();
        } catch (RuntimeException ignored) {
            return new PrescriptionInternalClient.PharmacyInventoryStats(0);
        }
    }

    private DoctorStatisticsResponse doctorStatistics(List<Registration> registrations) {
        int pendingCount = (int) registrations.stream()
                .filter(registration -> "PENDING".equals(registration.getStatus()) || "IN_PROGRESS".equals(registration.getStatus()))
                .count();
        int completedCount = (int) registrations.stream()
                .filter(registration -> "COMPLETED".equals(registration.getStatus()))
                .count();
        return new DoctorStatisticsResponse(pendingCount, completedCount, 0, 0);
    }

    private DoctorStatisticsResponse examStatistics(List<InspectionInternalClient.OrderSummary> orders) {
        int pendingCount = (int) orders.stream().filter(order -> isActiveOrder(order.status())).count();
        int completedToday = (int) orders.stream().filter(order -> completedToday(order.completedAt())).count();
        int abnormalCount = (int) orders.stream().filter(InspectionInternalClient.OrderSummary::abnormal).count();
        return new DoctorStatisticsResponse(pendingCount, completedToday, abnormalCount, 0);
    }

    private DoctorStatisticsResponse labStatistics(List<InspectionInternalClient.OrderSummary> orders) {
        int pendingCount = (int) orders.stream().filter(order -> isActiveOrder(order.status())).count();
        int completedToday = (int) orders.stream().filter(order -> completedToday(order.completedAt())).count();
        int abnormalCount = (int) orders.stream().filter(InspectionInternalClient.OrderSummary::abnormal).count();
        return new DoctorStatisticsResponse(pendingCount, completedToday, abnormalCount, 0);
    }

    private DoctorStatisticsResponse pharmacyStatistics(List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispense,
                                                        PrescriptionInternalClient.PharmacyInventoryStats inventoryStats) {
        int lowStockCount = inventoryStats == null ? 0 : (int) inventoryStats.lowStockCount();
        return new DoctorStatisticsResponse(pendingDispense.size(), 0, lowStockCount, pendingDispense.size());
    }

    private boolean isActiveOrder(String status) {
        return "PENDING".equals(status) || "PROCESSING".equals(status);
    }

    private boolean completedToday(LocalDateTime completedAt) {
        return completedAt != null && completedAt.toLocalDate().equals(LocalDate.now());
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
                        statusLevel(registration.getStatus()),
                        "查看",
                        "/patient-detail?registrationId=" + registration.getId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> examPendingTasks(List<InspectionInternalClient.OrderSummary> orders,
                                                         String typeName) {
        return orders.stream()
                .filter(order -> isActiveOrder(order.status()))
                .sorted(Comparator
                        .comparingInt((InspectionInternalClient.OrderSummary order) -> orderStatusWeight(order.status()))
                        .thenComparing(InspectionInternalClient.OrderSummary::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(order -> item(
                        safeText(order.patientName()),
                        safeText(order.itemName()) + "，来自" + safeText(order.departmentName()),
                        orderStatusLabel(order.status(), typeName),
                        orderStatusLevel(order.status()),
                        "PENDING".equals(order.status()) ? "开始" + typeName : "录入结果",
                        "PENDING".equals(order.status()) ? "/exam-orders" : "/result-entry?orderId=" + order.orderId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> labPendingTasks(List<InspectionInternalClient.OrderSummary> orders) {
        return orders.stream()
                .filter(order -> isActiveOrder(order.status()))
                .sorted(Comparator
                        .comparingInt((InspectionInternalClient.OrderSummary order) -> orderStatusWeight(order.status()))
                        .thenComparing(InspectionInternalClient.OrderSummary::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(order -> item(
                        safeText(order.patientName()),
                        safeText(order.itemName()) + "，来自" + safeText(order.departmentName()),
                        orderStatusLabel(order.status(), "检验"),
                        orderStatusLevel(order.status()),
                        "PENDING".equals(order.status()) ? "开始检验" : "录入结果",
                        "PENDING".equals(order.status()) ? "/lab-orders" : "/lab-result-entry?orderId=" + order.orderId()
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> pharmacyPendingTasks(List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispense) {
        return pendingDispense.stream()
                .limit(5)
                .map(prescription -> item(
                        safeText(prescription.patientName()),
                        "处方 " + safeText(prescription.prescriptionNo()) + " 待发药",
                        "待发药",
                        "warning",
                        "发药",
                        "/pharmacy-dispense"
                ))
                .toList();
    }

    private List<WorkbenchItemResponse> pharmacyPendingPrescriptions(List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispense) {
        return pendingDispense.stream()
                .limit(5)
                .map(prescription -> item(
                        drugSummary(prescription),
                        safeText(prescription.patientName()) + "，处方 " + safeText(prescription.prescriptionNo()),
                        "待发药",
                        "warning",
                        "发药",
                        "/pharmacy-dispense"
                ))
                .toList();
    }

    private String drugSummary(PrescriptionInternalClient.PrescriptionTaskSummary item) {
        String specification = item.firstDrugSpecification() == null || item.firstDrugSpecification().isBlank()
                ? ""
                : " " + item.firstDrugSpecification();
        return safeText(item.firstDrugName()) + specification;
    }

    private String patientDescription(Registration registration) {
        String gender = registration.getPatient().getGender() == null ? "-" : registration.getPatient().getGender();
        String age = registration.getPatient().getAge() == null ? "-" : registration.getPatient().getAge() + " 岁";
        String symptom = registration.getSymptomDescription() == null || registration.getSymptomDescription().isBlank()
                ? "暂无主诉"
                : registration.getSymptomDescription();
        return gender + "，" + age + "，排队号 " + registration.getQueueNo() + "，" + symptom;
    }

    private int statusWeight(String status) {
        return switch (status == null ? "" : status) {
            case "IN_PROGRESS" -> 0;
            case "PENDING" -> 1;
            case "CHECKED_IN" -> 1;
            case "COMPLETED" -> 2;
            case "CANCELLED" -> 3;
            case "SKIPPED", "NO_SHOW" -> 4;
            default -> 4;
        };
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待就诊";
            case "IN_PROGRESS" -> "就诊中";
            case "CHECKED_IN" -> "已签到";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "SKIPPED" -> "已跳过";
            case "NO_SHOW" -> "爽约";
            default -> status;
        };
    }

    private String statusLevel(String status) {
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
            case "doctor" -> "门诊医生";
            default -> "未配置角色";
        };
        return List.of(
                item("欢迎，" + account.getName(), "当前以" + roleName + "身份查看工作台", "系统", "normal", "", ""),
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
