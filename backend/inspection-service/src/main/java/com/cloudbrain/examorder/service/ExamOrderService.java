package com.cloudbrain.examorder.service;

import com.cloudbrain.common.BusinessException;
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
import com.cloudbrain.examlesion.service.ExamLesionService;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.EntityManager;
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

    private final com.cloudbrain.examai.ExamWorkflowService examWorkflow;
    private final com.cloudbrain.examarchive.ExamComparisonService comparisons;
    private final ExamOrderRepository examOrderRepository;
    private final ExamItemRepository examItemRepository;
    private final ExamResultRepository examResultRepository;
    private final RegistrationInternalClient registrationInternalClient;
    private final AuthInternalClient authInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final EntityManager entityManager;
    private final com.cloudbrain.device.service.ExamDeviceUsageService deviceUsage;
    private final ExamLesionService examLesionService;

    public ExamOrderService(ExamOrderRepository examOrderRepository,
                            ExamItemRepository examItemRepository,
                            ExamResultRepository examResultRepository,
                            RegistrationInternalClient registrationInternalClient,
                            AuthInternalClient authInternalClient,
                            NotificationInternalClient notificationInternalClient,
                            EntityManager entityManager,
                            com.cloudbrain.examai.ExamWorkflowService examWorkflow,
                            com.cloudbrain.examarchive.ExamComparisonService comparisons,
                            com.cloudbrain.device.service.ExamDeviceUsageService deviceUsage,
                            ExamLesionService examLesionService) {
        this.comparisons=comparisons;
        this.examWorkflow = examWorkflow;
        this.examOrderRepository = examOrderRepository;
        this.examItemRepository = examItemRepository;
        this.examResultRepository = examResultRepository;
        this.registrationInternalClient = registrationInternalClient;
        this.authInternalClient = authInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.entityManager = entityManager;
        this.deviceUsage = deviceUsage;
        this.examLesionService = examLesionService;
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
    public ExamOrderResponse startExam(DoctorAccount account, Long orderId) {
        return startExam(account, orderId, null);
    }

    @Transactional
    public ExamOrderResponse startExam(DoctorAccount account, Long orderId, Long deviceId) {
        requireExamDoctor(account);
        if (orderId == null) {
            throw new BusinessException("检查申请不能为空");
        }
        ExamOrder order = examOrderRepository.lock(orderId)
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));
        if (!ExamOrder.STATUS_PENDING.equals(order.getStatus())
                && !ExamOrder.STATUS_PROCESSING.equals(order.getStatus())) {
            throw new BusinessException("该检查申请不可开始处理");
        }
        deviceUsage.start(account, order, deviceId);
        if (ExamOrder.STATUS_PENDING.equals(order.getStatus())) {
            order.startProcessing();
        }
        return ExamOrderResponse.of(order);
    }

    @Transactional
    public ExamResultResponse completeExam(ExamOrderCompleteRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("检查申请不能为空");
        }
        if (isBlank(request.summary()) || isBlank(request.doctorInterpretation())) {
            throw new BusinessException("结果摘要和医生解读不能为空");
        }
        String comparisonText=comparisons.acceptForCompletion(request.orderId(),request.acceptedComparisonId(),request.comparisonVersion());
        ExamOrder order = examOrderRepository.lock(request.orderId()).orElseThrow(() -> new BusinessException("检查不存在"));
        if (!ExamOrder.STATUS_PROCESSING.equals(order.getStatus())) {
            throw new BusinessException("请先确认设备并开始检查，已完成或取消的申请不可重复提交");
        }
        deviceUsage.requireRegistered(order);
        String aiText = examWorkflow.acceptedText(order.getId(), request.acceptedDraftId(), request.aiInterpretation());
        if(comparisonText!=null)aiText=(aiText==null?"":aiText+"\n\n")+comparisonText;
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
        result.acceptDraft(request.acceptedDraftId());
        result.acceptComparison(request.acceptedComparisonId());
        order.complete();
        ExamResult saved = examResultRepository.save(result);
        examLesionService.publish(order, saved, request.acceptedDraftId());
        notifyPatient(order);
        return ExamResultResponse.of(saved);
    }

    @Transactional
    public ExamResultResponse completeExam(DoctorAccount account, ExamOrderCompleteRequest request) {
        requireExamDoctor(account);
        if(request!=null)comparisons.authorizeCompletion(account,request.acceptedComparisonId());
        ExamResultResponse response = completeExam(request);
        deviceUsage.complete(account, requireOrder(request.orderId()));
        return response;
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretExamResult(ClinicalResultAiInterpretationRequest request) {
        throw new BusinessException("旧版检查AI解读已停用，请使用识别资料、医生确认和报告草稿流程");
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
