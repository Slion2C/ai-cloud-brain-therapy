package com.cloudbrain.laborder.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.laborder.domain.LabItem;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.dto.DoctorLabResultResponse;
import com.cloudbrain.laborder.dto.LabDoctorOrderDetailResponse;
import com.cloudbrain.laborder.dto.LabOrderCompleteRequest;
import com.cloudbrain.laborder.dto.LabOrderCreateRequest;
import com.cloudbrain.laborder.dto.LabOrderResponse;
import com.cloudbrain.laborder.repository.LabItemRepository;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.domain.LabResult;
import com.cloudbrain.labresult.dto.LabResultResponse;
import com.cloudbrain.labresult.repository.LabResultRepository;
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
public class LabOrderService {

    private final LabOrderRepository labOrderRepository;
    private final LabItemRepository labItemRepository;
    private final LabResultRepository labResultRepository;
    private final RegistrationInternalClient registrationInternalClient;
    private final AuthInternalClient authInternalClient;
    private final AiInternalClient aiInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final EntityManager entityManager;

    public LabOrderService(LabOrderRepository labOrderRepository,
                           LabItemRepository labItemRepository,
                           LabResultRepository labResultRepository,
                           RegistrationInternalClient registrationInternalClient,
                           AuthInternalClient authInternalClient,
                           AiInternalClient aiInternalClient,
                           NotificationInternalClient notificationInternalClient,
                           EntityManager entityManager) {
        this.labOrderRepository = labOrderRepository;
        this.labItemRepository = labItemRepository;
        this.labResultRepository = labResultRepository;
        this.registrationInternalClient = registrationInternalClient;
        this.authInternalClient = authInternalClient;
        this.aiInternalClient = aiInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.entityManager = entityManager;
    }

    @Transactional
    public List<LabOrderResponse> create(DoctorAccount doctorAccount, LabOrderCreateRequest request) {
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

        List<LabOrderResponse> responses = new ArrayList<>();
        for (Long itemId : distinctIds(request.itemIds())) {
            LabItem item = labItemRepository.findById(itemId)
                    .orElseThrow(() -> new BusinessException("检验项目不存在"));
            if (!Boolean.TRUE.equals(item.getEnabled())) {
                throw new BusinessException("检验项目不可用");
            }
            if (labOrderRepository.existsByRegistrationIdAndLabItemIdAndStatusNot(
                    request.registrationId(), itemId, LabOrder.STATUS_CANCELLED)) {
                throw new BusinessException("本次挂号已开立该检验项目");
            }
            LabOrder order = new LabOrder(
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
            responses.add(LabOrderResponse.of(labOrderRepository.save(order)));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public List<LabOrderResponse> doctorList(DoctorAccount doctorAccount, Long patientId, Long registrationId) {
        AuthInternalClient.DoctorAccountSummary doctor = requireDoctor(doctorAccount);
        return labOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctor.linkedDoctorId()).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(LabOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DoctorLabResultResponse> doctorResultList(DoctorAccount doctorAccount, Long patientId, Long registrationId) {
        AuthInternalClient.DoctorAccountSummary doctor = requireDoctor(doctorAccount);
        return labOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctor.linkedDoctorId()).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(order -> DoctorLabResultResponse.of(order, findResult(order)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LabOrderResponse> labDoctorList(String status, String keyword) {
        List<LabOrder> orders = status == null || status.isBlank()
                ? labOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(LabOrder.STATUS_PENDING, LabOrder.STATUS_PROCESSING))
                : labOrderRepository.findByStatusOrderByCreatedAtDesc(status);
        String normalizedKeyword = normalize(keyword);
        return orders.stream()
                .filter(order -> matchesKeyword(order, normalizedKeyword))
                .map(LabOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LabDoctorOrderDetailResponse> labDoctorList(DoctorAccount account, String status, String keyword) {
        requireLabDoctor(account);
        return labDoctorList(status, keyword).stream()
                .map(response -> labDoctorDetail(response.orderId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public LabDoctorOrderDetailResponse labDoctorDetail(Long orderId) {
        return LabDoctorOrderDetailResponse.of(requireOrder(orderId));
    }

    @Transactional(readOnly = true)
    public LabDoctorOrderDetailResponse labDoctorDetail(DoctorAccount account, Long orderId) {
        requireLabDoctor(account);
        return labDoctorDetail(orderId);
    }

    @Transactional
    public LabOrderResponse startLab(Long orderId) {
        LabOrder order = requireOrder(orderId);
        if (!LabOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BusinessException("只有待检验申请可以开始处理");
        }
        order.startProcessing();
        return LabOrderResponse.of(order);
    }

    @Transactional
    public LabDoctorOrderDetailResponse startLab(DoctorAccount account, Long orderId) {
        requireLabDoctor(account);
        startLab(orderId);
        return labDoctorDetail(orderId);
    }

    @Transactional
    public LabResultResponse completeLab(LabOrderCompleteRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("检验申请不能为空");
        }
        if (isBlank(request.resultSummary()) || isBlank(request.doctorInterpretation())) {
            throw new BusinessException("结果摘要和医生解读不能为空");
        }
        LabOrder order = requireOrder(request.orderId());
        if (LabOrder.STATUS_COMPLETED.equals(order.getStatus()) || LabOrder.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BusinessException("该检验申请不可重复完成");
        }
        String aiText = request.aiInterpretation();
        if (isBlank(aiText) || aiText.contains("暂不接入 AI")) {
            aiText = interpretLabResult(new ClinicalResultAiInterpretationRequest(
                    order.getId(), null, request.resultSummary(), request.abnormalFlags(), request.doctorInterpretation(), null, request.remark(),
                    null, null
            )).aiInterpretation();
        }
        LabResult result = new LabResult(
                order.getPatient(),
                order.getDoctor(),
                order.getDepartment(),
                order.getRegistration(),
                order,
                order.getOrderNo(),
                order.getLabItem().getName(),
                order.getLabItem().getSampleType(),
                LocalDateTime.now(),
                request.resultSummary(),
                request.abnormalFlags(),
                request.doctorInterpretation(),
                aiText,
                "LAB_DOCTOR_ENTRY"
        );
        order.complete();
        LabResult saved = labResultRepository.save(result);
        notifyPatient(order);
        return LabResultResponse.of(saved);
    }

    @Transactional
    public LabResultResponse completeLab(DoctorAccount account, LabOrderCompleteRequest request) {
        requireLabDoctor(account);
        return completeLab(request);
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretLabResult(ClinicalResultAiInterpretationRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("检验申请不能为空");
        }
        LabOrder order = requireOrder(request.orderId());
        AuthInternalClient.PatientSummary patient = authInternalClient.patient(order.getPatient().getId());
        AiInternalClient.ClinicalInterpretation response = aiInternalClient.interpretClinicalResult(
                new AiInternalClient.ClinicalInterpretRequest(
                        "LAB",
                        patient.name(),
                        patient.age(),
                        patient.gender(),
                        patient.allergyHistory(),
                        patient.pastHistory(),
                        patient.currentMedication(),
                        order.getLabItem().getName(),
                        order.getLabItem().getCategory(),
                        order.getClinicalDiagnosis(),
                        order.getPurpose(),
                        request.normalizedSummary(),
                        request.abnormalFlags(),
                        request.doctorInterpretation(),
                        null, null, null
                )
        );
        return new ClinicalResultAiInterpretationResponse(response.aiInterpretation(), response.modelUsed(), response.mockUsed());
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretLabResult(DoctorAccount account, ClinicalResultAiInterpretationRequest request) {
        requireLabDoctor(account);
        return interpretLabResult(request);
    }

    private LabOrder requireOrder(Long orderId) {
        return labOrderRepository.findWithDetailById(orderId)
                .orElseThrow(() -> new BusinessException(404, "检验申请不存在"));
    }

    private AuthInternalClient.DoctorAccountSummary requireDoctor(DoctorAccount doctorAccount) {
        if (doctorAccount == null || doctorAccount.getId() == null) {
            throw new BusinessException(401, "医生未登录");
        }
        if (!"doctor".equals(authInternalClient.doctorAccount(doctorAccount.getId()).roleId())) {
            throw new BusinessException(403, "仅门诊医生可开立检验申请");
        }
        AuthInternalClient.DoctorAccountSummary summary = authInternalClient.doctorAccount(doctorAccount.getId());
        if (summary.linkedDoctorId() == null) {
            throw new BusinessException("医生账号未关联可挂号医生");
        }
        return summary;
    }

    private void requireLabDoctor(DoctorAccount account) {
        if (account == null || account.getId() == null) {
            throw new BusinessException(401, "医生未登录");
        }
        if (!"lab".equals(authInternalClient.doctorAccount(account.getId()).roleId())) {
            throw new BusinessException(403, "仅检验医生可处理检验申请");
        }
    }

    private void validateCreateRequest(LabOrderCreateRequest request) {
        if (request == null || request.registrationId() == null || request.patientId() == null) {
            throw new BusinessException("registrationId 和 patientId 不能为空");
        }
        if (request.itemIds() == null || request.itemIds().isEmpty()) {
            throw new BusinessException("检验项目不能为空");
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

    private LabResult findResult(LabOrder order) {
        return labResultRepository.findByLabOrderId(order.getId()).orElse(null);
    }

    private boolean matchesKeyword(LabOrder order, String keyword) {
        if (keyword == null) {
            return true;
        }
        return contains(order.getOrderNo(), keyword)
                || contains(order.getPatient().getName(), keyword)
                || contains(order.getLabItem().getName(), keyword)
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

    private void notifyPatient(LabOrder order) {
        try {
            notificationInternalClient.create(new NotificationInternalClient.CreateNotificationRequest(
                    "PATIENT",
                    order.getPatient().getId(),
                    "LAB_RESULT_COMPLETED",
                    "检验结果已完成",
                    "您的 " + order.getLabItem().getName() + " 检验结果已完成，请及时查看。"
            ));
        } catch (RuntimeException ignored) {
            // Notification delivery must not block result completion.
        }
    }

    private String nextOrderNo() {
        return "LABO" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
