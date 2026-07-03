package com.cloudbrain.examorder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@Transactional(readOnly = true)
public class InternalInspectionOrderController {

    private final ExamOrderRepository examOrderRepository;
    private final LabOrderRepository labOrderRepository;
    private final ExamResultRepository examResultRepository;
    private final LabResultRepository labResultRepository;

    public InternalInspectionOrderController(ExamOrderRepository examOrderRepository,
                                             LabOrderRepository labOrderRepository,
                                             ExamResultRepository examResultRepository,
                                             LabResultRepository labResultRepository) {
        this.examOrderRepository = examOrderRepository;
        this.labOrderRepository = labOrderRepository;
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
    }

    @GetMapping("/internal/exam-orders/patients/{patientId}")
    public Result<List<OrderSummaryResponse>> patientExamOrders(@PathVariable Long patientId) {
        return Result.success(examOrderRepository.findByPatientIdOrderByCreatedAtDesc(patientId)
                .stream().map(this::toExamOrderSummary).toList());
    }

    @GetMapping("/internal/lab-orders/patients/{patientId}")
    public Result<List<OrderSummaryResponse>> patientLabOrders(@PathVariable Long patientId) {
        return Result.success(labOrderRepository.findByPatientIdOrderByCreatedAtDesc(patientId)
                .stream().map(this::toLabOrderSummary).toList());
    }

    @GetMapping("/internal/exam-orders/active")
    public Result<List<OrderSummaryResponse>> activeExamOrders(@RequestParam(defaultValue = "5") int limit) {
        return Result.success(examOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(
                        ExamOrder.STATUS_PENDING,
                        ExamOrder.STATUS_PROCESSING
                )).stream()
                .limit(Math.max(1, limit))
                .map(this::toExamOrderSummary)
                .toList());
    }

    @GetMapping("/internal/lab-orders/active")
    public Result<List<OrderSummaryResponse>> activeLabOrders(@RequestParam(defaultValue = "5") int limit) {
        return Result.success(labOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(
                        LabOrder.STATUS_PENDING,
                        LabOrder.STATUS_PROCESSING
                )).stream()
                .limit(Math.max(1, limit))
                .map(this::toLabOrderSummary)
                .toList());
    }

    private OrderSummaryResponse toExamOrderSummary(ExamOrder order) {
        boolean abnormal = examResultRepository.findByExamNo(order.getOrderNo())
                .map(result -> isAbnormal(result.getAbnormalFlags()))
                .orElse(false);
        return new OrderSummaryResponse(
                order.getId(),
                order.getOrderNo(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getExamItem().getName(),
                order.getDepartment().getName(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getCompletedAt(),
                abnormal
        );
    }

    private OrderSummaryResponse toLabOrderSummary(LabOrder order) {
        boolean abnormal = labResultRepository.findByLabOrderId(order.getId())
                .map(result -> isAbnormal(result.getAbnormalFlags()))
                .orElse(false);
        return new OrderSummaryResponse(
                order.getId(),
                order.getOrderNo(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getLabItem().getName(),
                order.getDepartment().getName(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getCompletedAt(),
                abnormal
        );
    }

    private boolean isAbnormal(String abnormalFlags) {
        if (abnormalFlags == null || abnormalFlags.isBlank()) {
            return false;
        }
        return !abnormalFlags.contains("未见明显异常")
                && !abnormalFlags.contains("正常")
                && !abnormalFlags.contains("无异常");
    }

    public record OrderSummaryResponse(Long orderId, String orderNo, Long patientId, String patientName,
                                       String itemName, String departmentName, String status,
                                       LocalDateTime createdAt, LocalDateTime completedAt,
                                       boolean abnormal) {
    }
}
