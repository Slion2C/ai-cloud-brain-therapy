package com.cloudbrain.examorder.service;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.dto.DoctorExamResultResponse;
import com.cloudbrain.examorder.dto.ExamDoctorOrderDetailResponse;
import com.cloudbrain.examorder.dto.ExamOrderCompleteRequest;
import com.cloudbrain.examorder.dto.ExamOrderCreateRequest;
import com.cloudbrain.examorder.dto.ExamOrderResponse;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ExamOrderService {

    private final ExamOrderRepository examOrderRepository;
    private final ExamItemRepository examItemRepository;
    private final ExamResultRepository examResultRepository;
    private final RegistrationInternalClient registrationInternalClient;
    private final AuthInternalClient authInternalClient;
    private final AiInternalClient aiInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final EntityManager entityManager;
    private final ExamAttachmentRepository examAttachmentRepository;
    private final ObjectProvider<AttachmentStorageService> attachmentStorageProvider;

    public ExamOrderService(ExamOrderRepository examOrderRepository,
                            ExamItemRepository examItemRepository,
                            ExamResultRepository examResultRepository,
                            RegistrationInternalClient registrationInternalClient,
                            AuthInternalClient authInternalClient,
                            AiInternalClient aiInternalClient,
                            NotificationInternalClient notificationInternalClient,
                            EntityManager entityManager,
                            ExamAttachmentRepository examAttachmentRepository,
                            ObjectProvider<AttachmentStorageService> attachmentStorageProvider) {
        this.examOrderRepository = examOrderRepository;
        this.examItemRepository = examItemRepository;
        this.examResultRepository = examResultRepository;
        this.registrationInternalClient = registrationInternalClient;
        this.authInternalClient = authInternalClient;
        this.aiInternalClient = aiInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.entityManager = entityManager;
        this.examAttachmentRepository = examAttachmentRepository;
        this.attachmentStorageProvider = attachmentStorageProvider;
    }

    @Transactional
    public List<ExamOrderResponse> create(DoctorAccount doctorAccount, ExamOrderCreateRequest request) {
        validateCreateRequest(request);
        AuthInternalClient.DoctorAccountSummary doctor = requireDoctor(doctorAccount);
        RegistrationInternalClient.DoctorRegistrationAccess access =
                registrationInternalClient.doctorAccess(request.registrationId(), doctorAccount.getId());
        if (!access.allowed()) {
            throw new BusinessException(403, access.reason() == null ? "无门诊医生权限" : access.reason());
        }
        if (!request.patientId().equals(access.patientId())) {
            throw new BusinessException("挂号患者与申请患者不匹配");
        }
        RegistrationInternalClient.RegistrationSummary registration =
                registrationInternalClient.registration(request.registrationId());

        List<ExamOrderResponse> responses = new ArrayList<>();
        for (Long itemId : distinctIds(request.itemIds())) {
            ExamItem item = examItemRepository.findById(itemId)
                    .orElseThrow(() -> new BusinessException("检查项目不存在"));
            if (!Boolean.TRUE.equals(item.getEnabled())) {
                throw new BusinessException("检查项目不可用");
            }
            if (examOrderRepository.existsByRegistrationIdAndExamItemIdAndStatusNot(
                    request.registrationId(), itemId, ExamOrder.STATUS_CANCELLED)) {
                throw new BusinessException("本次挂号已开立该检查项目");
            }
            ExamOrder order = new ExamOrder(
                    nextOrderNo(),
                    entityManager.getReference(Patient.class, request.patientId()),
                    entityManager.getReference(Doctor.class, doctor.linkedDoctorId()),
                    entityManager.getReference(Department.class, registration.departmentId()),
                    entityManager.getReference(Registration.class, request.registrationId()),
                    item,
                    request.clinicalDiagnosis(),
                    request.purpose(),
                    request.remark()
            );
            responses.add(ExamOrderResponse.of(examOrderRepository.save(order)));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public List<ExamOrderResponse> doctorList(DoctorAccount doctorAccount, Long patientId, Long registrationId) {
        AuthInternalClient.DoctorAccountSummary doctor = requireDoctor(doctorAccount);
        return examOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctor.linkedDoctorId()).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(ExamOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DoctorExamResultResponse> doctorResultList(DoctorAccount doctorAccount, Long patientId, Long registrationId) {
        AuthInternalClient.DoctorAccountSummary doctor = requireDoctor(doctorAccount);
        return examOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctor.linkedDoctorId()).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(order -> DoctorExamResultResponse.of(order, findResult(order)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExamOrderResponse> examDoctorList(String status, String keyword) {
        List<ExamOrder> orders = status == null || status.isBlank()
                ? examOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(ExamOrder.STATUS_PENDING, ExamOrder.STATUS_PROCESSING))
                : examOrderRepository.findByStatusOrderByCreatedAtDesc(status);
        String normalizedKeyword = normalize(keyword);
        return orders.stream()
                .filter(order -> matchesKeyword(order, normalizedKeyword))
                .map(ExamOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExamOrderResponse> examDoctorList(DoctorAccount account, String status, String keyword) {
        requireExamDoctor(account);
        return examDoctorList(status, keyword);
    }

    @Transactional(readOnly = true)
    public ExamDoctorOrderDetailResponse examDoctorDetail(Long orderId) {
        return ExamDoctorOrderDetailResponse.of(requireOrder(orderId));
    }

    @Transactional(readOnly = true)
    public ExamDoctorOrderDetailResponse examDoctorDetail(DoctorAccount account, Long orderId) {
        requireExamDoctor(account);
        return examDoctorDetail(orderId);
    }

    @Transactional
    public ExamOrderResponse startExam(Long orderId) {
        ExamOrder order = requireOrder(orderId);
        if (!ExamOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BusinessException("只有待检查申请可以开始处理");
        }
        order.startProcessing();
        return ExamOrderResponse.of(order);
    }

    @Transactional
    public ExamOrderResponse startExam(DoctorAccount account, Long orderId) {
        requireExamDoctor(account);
        return startExam(orderId);
    }

    @Transactional
    public ExamResultResponse completeExam(ExamOrderCompleteRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("检查申请不能为空");
        }
        if (isBlank(request.summary()) || isBlank(request.doctorInterpretation())) {
            throw new BusinessException("结果摘要和医生解读不能为空");
        }
        ExamOrder order = requireOrder(request.orderId());
        if (ExamOrder.STATUS_COMPLETED.equals(order.getStatus()) || ExamOrder.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BusinessException("该检查申请不可重复完成");
        }
        String aiText = request.aiInterpretation();
        if (isBlank(aiText) || aiText.contains("暂不接入 AI")) {
            aiText = interpretExamResult(new ClinicalResultAiInterpretationRequest(
                    order.getId(), request.summary(), null, request.abnormalFlags(), request.doctorInterpretation(), null, request.remark(),
                    null, null
            )).aiInterpretation();
        }
        ExamResult result = new ExamResult(
                order.getPatient(),
                order.getDoctor(),
                order.getDepartment(),
                order.getRegistration(),
                order.getOrderNo(),
                order.getExamItem().getName(),
                order.getExamItem().getCategory(),
                LocalDateTime.now(),
                request.summary(),
                request.abnormalFlags(),
                request.doctorInterpretation(),
                aiText,
                "EXAM_DOCTOR_ENTRY"
        );
        order.complete();
        ExamResult saved = examResultRepository.save(result);
        notifyPatient(order);
        return ExamResultResponse.of(saved);
    }

    @Transactional
    public ExamResultResponse completeExam(DoctorAccount account, ExamOrderCompleteRequest request) {
        requireExamDoctor(account);
        return completeExam(request);
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretExamResult(ClinicalResultAiInterpretationRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("检查申请不能为空");
        }
        ExamOrder order = requireOrder(request.orderId());
        AuthInternalClient.PatientSummary patient = authInternalClient.patient(order.getPatient().getId());
        AttachmentContext attachments = resolveAttachments(order.getId(), request.attachmentIds());
        String examType = request.examType() == null || request.examType().isBlank()
                ? inferExamType(order.getExamItem())
                : request.examType().trim().toUpperCase(Locale.ROOT);
        AiInternalClient.ClinicalInterpretation response = aiInternalClient.interpretClinicalResult(
                new AiInternalClient.ClinicalInterpretRequest(
                        "EXAM",
                        patient.name(),
                        patient.age(),
                        patient.gender(),
                        patient.allergyHistory(),
                        patient.pastHistory(),
                        patient.currentMedication(),
                        order.getExamItem().getName(),
                        order.getExamItem().getCategory(),
                        order.getClinicalDiagnosis(),
                        order.getPurpose(),
                        request.normalizedSummary(),
                        request.abnormalFlags(),
                        request.doctorInterpretation(),
                        attachments.urls(),
                        attachments.descriptions(),
                        examType
                )
        );
        return new ClinicalResultAiInterpretationResponse(response.aiInterpretation(), response.modelUsed(), response.mockUsed());
    }

    private AttachmentContext resolveAttachments(Long orderId, List<Long> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty()) {
            return AttachmentContext.EMPTY;
        }
        AttachmentStorageService storage = attachmentStorageProvider.getIfAvailable();
        if (storage == null) {
            return AttachmentContext.EMPTY;
        }
        List<ExamAttachment> found = examAttachmentRepository.findAllById(requestedIds);
        List<String> urls = new ArrayList<>();
        List<String> descriptions = new ArrayList<>();
        for (ExamAttachment att : found) {
            if (!orderId.equals(att.getOrderId()) || !ExamAttachment.STATUS_READY.equals(att.getStatus())) {
                continue;
            }
            try {
                urls.add(storage.presignedDownloadUrl(att.getBucketName(), att.getObjectKey()));
                descriptions.add(att.getFileType() + " · " + att.getOriginalName());
            } catch (RuntimeException ignored) {
                // 单张附件生成失败不阻塞整次解读
            }
        }
        return new AttachmentContext(urls, descriptions);
    }

    private String inferExamType(ExamItem item) {
        if (item == null) {
            return "OTHER";
        }
        String source = ((item.getName() == null ? "" : item.getName()) + " "
                + (item.getCategory() == null ? "" : item.getCategory())).toUpperCase(Locale.ROOT);
        if (source.contains("CT")) return "CT";
        if (source.contains("ECG") || source.contains("心电")) return "ECG";
        if (source.contains("MRI") || source.contains("磁共振")) return "MRI";
        if (source.contains("超声") || source.contains("US ") || source.contains("B超")) return "US";
        if (source.contains("X光") || source.contains("XRAY") || source.contains("X 光") || source.contains("摄片") || source.contains("X-RAY")) return "XRAY";
        return "OTHER";
    }

    private record AttachmentContext(List<String> urls, List<String> descriptions) {
        static final AttachmentContext EMPTY = new AttachmentContext(List.of(), List.of());
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretExamResult(DoctorAccount account, ClinicalResultAiInterpretationRequest request) {
        requireExamDoctor(account);
        return interpretExamResult(request);
    }

    private ExamOrder requireOrder(Long orderId) {
        return examOrderRepository.findWithDetailById(orderId)
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));
    }

    private AuthInternalClient.DoctorAccountSummary requireDoctor(DoctorAccount doctorAccount) {
        if (doctorAccount == null || doctorAccount.getId() == null) {
            throw new BusinessException(401, "医生未登录");
        }
        if (!"doctor".equals(authInternalClient.doctorAccount(doctorAccount.getId()).roleId())) {
            throw new BusinessException(403, "仅门诊医生可开立检查申请");
        }
        AuthInternalClient.DoctorAccountSummary summary = authInternalClient.doctorAccount(doctorAccount.getId());
        if (summary.linkedDoctorId() == null) {
            throw new BusinessException("医生账号未关联可挂号医生");
        }
        return summary;
    }

    private void requireExamDoctor(DoctorAccount account) {
        if (account == null || account.getId() == null) {
            throw new BusinessException(401, "医生未登录");
        }
        if (!"exam".equals(authInternalClient.doctorAccount(account.getId()).roleId())) {
            throw new BusinessException(403, "仅检查医生可处理检查申请");
        }
    }

    private void validateCreateRequest(ExamOrderCreateRequest request) {
        if (request == null || request.registrationId() == null || request.patientId() == null) {
            throw new BusinessException("registrationId 和 patientId 不能为空");
        }
        if (request.itemIds() == null || request.itemIds().isEmpty()) {
            throw new BusinessException("检查项目不能为空");
        }
        if (isBlank(request.clinicalDiagnosis())) {
            throw new BusinessException("临床诊断不能为空");
        }
    }

    private List<Long> distinctIds(List<Long> ids) {
        Set<Long> set = new LinkedHashSet<>(ids);
        if (set.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException("项目 ID 不合法");
        }
        return set.stream().toList();
    }

    private ExamResult findResult(ExamOrder order) {
        return examResultRepository.findByExamNo(order.getOrderNo()).orElse(null);
    }

    private boolean matchesKeyword(ExamOrder order, String keyword) {
        if (keyword == null) {
            return true;
        }
        return contains(order.getOrderNo(), keyword)
                || contains(order.getPatient().getName(), keyword)
                || contains(order.getExamItem().getName(), keyword)
                || contains(order.getClinicalDiagnosis(), keyword);
    }

    private String normalize(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim().toLowerCase(Locale.ROOT);
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private void notifyPatient(ExamOrder order) {
        try {
            notificationInternalClient.create(new NotificationInternalClient.CreateNotificationRequest(
                    "PATIENT",
                    order.getPatient().getId(),
                    "EXAM_RESULT_COMPLETED",
                    "检查结果已完成",
                    "您的 " + order.getExamItem().getName() + " 检查结果已完成，请及时查看。"
            ));
        } catch (RuntimeException ignored) {
            // Notification delivery must not block result completion.
        }
    }

    private String nextOrderNo() {
        return "EXO" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
