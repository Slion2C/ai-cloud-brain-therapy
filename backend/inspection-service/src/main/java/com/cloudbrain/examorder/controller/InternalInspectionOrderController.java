package com.cloudbrain.examorder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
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
    private final ExamAttachmentRepository examAttachmentRepository;

    public InternalInspectionOrderController(ExamOrderRepository examOrderRepository,
                                             LabOrderRepository labOrderRepository,
                                             ExamResultRepository examResultRepository,
                                             LabResultRepository labResultRepository,
                                             ExamAttachmentRepository examAttachmentRepository) {
        this.examOrderRepository = examOrderRepository;
        this.labOrderRepository = labOrderRepository;
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
        this.examAttachmentRepository = examAttachmentRepository;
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

    @GetMapping("/internal/admin/inspection/orders")
    public Result<List<OrderSummaryResponse>> adminOrders(
            @RequestParam(required = false, defaultValue = "ACTIVE") String status,
            @RequestParam(required = false, defaultValue = "200") int limit) {
        String normalized = status == null ? "ACTIVE" : status.trim().toUpperCase();
        List<OrderSummaryResponse> exams = findExamOrders(normalized).stream().map(this::toExamOrderSummary).toList();
        List<OrderSummaryResponse> labs = findLabOrders(normalized).stream().map(this::toLabOrderSummary).toList();
        return Result.success(java.util.stream.Stream.concat(exams.stream(), labs.stream())
                .filter(item -> !"CRITICAL".equals(normalized) || item.abnormal())
                .sorted(java.util.Comparator.comparing(OrderSummaryResponse::createdAt).reversed())
                .limit(Math.max(1, Math.min(500, limit))).toList());
    }

    private List<ExamOrder> findExamOrders(String status) {
        if ("ACTIVE".equals(status)) return examOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(ExamOrder.STATUS_PENDING, ExamOrder.STATUS_PROCESSING));
        if ("COMPLETED".equals(status) || "REPORT".equals(status)) return examOrderRepository.findByStatusOrderByCreatedAtDesc(ExamOrder.STATUS_COMPLETED);
        return examOrderRepository.findAllByOrderByCreatedAtDesc();
    }

    private List<LabOrder> findLabOrders(String status) {
        if ("ACTIVE".equals(status)) return labOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(LabOrder.STATUS_PENDING, LabOrder.STATUS_PROCESSING));
        if ("COMPLETED".equals(status) || "REPORT".equals(status)) return labOrderRepository.findByStatusOrderByCreatedAtDesc(LabOrder.STATUS_COMPLETED);
        return labOrderRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/internal/admin/inspection/attachments")
    public Result<List<AttachmentSummaryResponse>> adminAttachments(
            @RequestParam(required = false, defaultValue = "200") int limit) {
        return Result.success(examAttachmentRepository.findAll().stream()
                .filter(attachment -> ExamAttachment.STATUS_READY.equals(attachment.getStatus()))
                .sorted(java.util.Comparator.comparing(ExamAttachment::getCreatedAt).reversed())
                .limit(Math.max(1, Math.min(500, limit)))
                .map(attachment -> new AttachmentSummaryResponse(attachment.getId(), attachment.getOrderId(),
                        attachment.getPatientId(), attachment.getFileType(), attachment.getOriginalName(),
                        attachment.getMimeType(), attachment.getSizeBytes(), attachment.getCreatedAt(),
                        attachment.getConfirmedAt()))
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

    public record AttachmentSummaryResponse(Long attachmentId, Long orderId, Long patientId, String fileType,
                                            String originalName, String mimeType, long sizeBytes,
                                            LocalDateTime createdAt, LocalDateTime confirmedAt) {
    }
}
