package com.cloudbrain.statistics.service;

import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Service
@Transactional(readOnly = true)
public class InspectionStatisticsService {

    private final ExamOrderRepository examOrderRepository;
    private final LabOrderRepository labOrderRepository;
    private final ExamResultRepository examResultRepository;
    private final LabResultRepository labResultRepository;

    public InspectionStatisticsService(ExamOrderRepository examOrderRepository,
                                       LabOrderRepository labOrderRepository,
                                       ExamResultRepository examResultRepository,
                                       LabResultRepository labResultRepository) {
        this.examOrderRepository = examOrderRepository;
        this.labOrderRepository = labOrderRepository;
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
    }

    public OverviewStatistics overview(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return new OverviewStatistics(
                filteredExamOrderCount(startDate, endDate, departmentId, doctorId),
                filteredLabOrderCount(startDate, endDate, departmentId, doctorId)
        );
    }

    public InspectionStatistics inspection(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        long examOrderCount = filteredExamOrderCount(startDate, endDate, departmentId, doctorId);
        long labOrderCount = filteredLabOrderCount(startDate, endDate, departmentId, doctorId);
        long examCompletedCount = examOrderRepository.findAll().stream()
                .filter(order -> matchesOrder(order.getCreatedAt(), order.getDepartment() == null ? null : order.getDepartment().getId(), order.getDoctor() == null ? null : order.getDoctor().getId(),
                        startDate, endDate, departmentId, doctorId))
                .filter(order -> ExamOrder.STATUS_COMPLETED.equals(order.getStatus()))
                .count();
        long labCompletedCount = labOrderRepository.findAll().stream()
                .filter(order -> matchesOrder(order.getCreatedAt(), order.getDepartment() == null ? null : order.getDepartment().getId(), order.getDoctor() == null ? null : order.getDoctor().getId(),
                        startDate, endDate, departmentId, doctorId))
                .filter(order -> LabOrder.STATUS_COMPLETED.equals(order.getStatus()))
                .count();
        long abnormalResultCount = examResultRepository.findAll().stream()
                .filter(result -> matchesOrder(result.getCreatedAt(), result.getDepartment() == null ? null : result.getDepartment().getId(),
                        result.getDoctor() == null ? null : result.getDoctor().getId(), startDate, endDate,
                        departmentId, doctorId))
                .filter(result -> abnormal(result.getAbnormalFlags()))
                .count()
                + labResultRepository.findAll().stream()
                .filter(result -> matchesOrder(result.getCreatedAt(), result.getDepartment() == null ? null : result.getDepartment().getId(),
                        result.getDoctor() == null ? null : result.getDoctor().getId(), startDate, endDate,
                        departmentId, doctorId))
                .filter(result -> abnormal(result.getAbnormalFlags()))
                .count();
        long totalOrders = examOrderCount + labOrderCount;
        double completionRate = totalOrders == 0 ? 0 : round4((examCompletedCount + labCompletedCount) / (double) totalOrders);
        return new InspectionStatistics(examOrderCount, examCompletedCount, labOrderCount, labCompletedCount,
                abnormalResultCount, completionRate);
    }

    private long filteredExamOrderCount(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return examOrderRepository.findAll().stream()
                .filter(order -> matchesOrder(order.getCreatedAt(), order.getDepartment() == null ? null : order.getDepartment().getId(), order.getDoctor() == null ? null : order.getDoctor().getId(),
                        startDate, endDate, departmentId, doctorId))
                .count();
    }

    private long filteredLabOrderCount(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return labOrderRepository.findAll().stream()
                .filter(order -> matchesOrder(order.getCreatedAt(), order.getDepartment() == null ? null : order.getDepartment().getId(), order.getDoctor() == null ? null : order.getDoctor().getId(),
                        startDate, endDate, departmentId, doctorId))
                .count();
    }

    private boolean matchesOrder(LocalDateTime createdAt, Long actualDepartmentId, Long actualDoctorId,
                                 LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        if (createdAt == null) {
            return false;
        }
        LocalDateTime start = (startDate == null ? LocalDate.now().minusDays(30) : startDate).atStartOfDay();
        LocalDateTime end = (endDate == null ? LocalDate.now() : endDate).atTime(LocalTime.MAX);
        return !createdAt.isBefore(start)
                && !createdAt.isAfter(end)
                && (departmentId == null || departmentId.equals(actualDepartmentId))
                && (doctorId == null || doctorId.equals(actualDoctorId));
    }

    private boolean abnormal(String abnormalFlags) {
        if (abnormalFlags == null || abnormalFlags.isBlank()) {
            return false;
        }
        String value = abnormalFlags.trim();
        return !value.contains("正常") && !value.contains("未见明显异常") && !value.contains("无异常")
                && !value.contains("姝ｅ父") && !value.contains("鏈鏄庢樉寮傚父");
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    public record OverviewStatistics(long examOrderCount, long labOrderCount) {
    }

    public record InspectionStatistics(long examOrderCount, long examCompletedCount, long labOrderCount,
                                       long labCompletedCount, long abnormalResultCount, double completionRate) {
    }
}
