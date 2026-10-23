package com.cloudbrain.laborder.service;

import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.clinicalai.service.ClinicalResultAiInterpretationService;
import com.cloudbrain.clinicalai.service.ClinicalResultContext;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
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
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

@Service
public class LabOrderService {

    private static final DateTimeFormatter ORDER_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final LabOrderRepository labOrderRepository;
    private final LabItemRepository labItemRepository;
    private final RegistrationRepository registrationRepository;
    private final LabResultRepository labResultRepository;
    private final ClinicalResultAiInterpretationService aiInterpretationService;
    private final MedicalRecordRepository medicalRecordRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final NotificationService notificationService;
    private final LabDeviceService labDeviceService;

    public LabOrderService(LabOrderRepository labOrderRepository,
                           LabItemRepository labItemRepository,
                           RegistrationRepository registrationRepository,
                           LabResultRepository labResultRepository,
                           ClinicalResultAiInterpretationService aiInterpretationService,
                           MedicalRecordRepository medicalRecordRepository,
                           DoctorAccountRepository doctorAccountRepository,
                           NotificationService notificationService,
                           LabDeviceService labDeviceService) {
        this.labOrderRepository = labOrderRepository;
        this.labItemRepository = labItemRepository;
        this.registrationRepository = registrationRepository;
        this.labResultRepository = labResultRepository;
        this.aiInterpretationService = aiInterpretationService;
        this.medicalRecordRepository = medicalRecordRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.notificationService = notificationService;
        this.labDeviceService = labDeviceService;
    }

    @Transactional(readOnly = true)
    public List<LabOrderResponse> doctorList(DoctorAccount account, Long patientId) {
        requireOutpatientDoctor(account);
        Long doctorId = account.getLinkedDoctor().getId();
        return labOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctorId).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .map(LabOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DoctorLabResultResponse> doctorResultList(DoctorAccount account, Long patientId, Long registrationId) {
        requireOutpatientDoctor(account);
        Long doctorId = account.getLinkedDoctor().getId();
        return labOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctorId).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(order -> DoctorLabResultResponse.of(
                        order,
                        labResultRepository.findByLabOrderId(order.getId()).orElse(null)
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LabDoctorOrderDetailResponse> labDoctorList(DoctorAccount account, String status, String keyword) {
        requireLabDoctor(account);
        return findLabDoctorOrders(status).stream()
                .filter(order -> matchesKeyword(order, keyword))
                .map(LabDoctorOrderDetailResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public LabDoctorOrderDetailResponse labDoctorDetail(DoctorAccount account, Long orderId) {
        requireLabDoctor(account);
        return LabDoctorOrderDetailResponse.of(requireOrder(orderId));
    }

    @Transactional
    public LabDoctorOrderDetailResponse startLab(DoctorAccount account, Long orderId, Long deviceId) {
        requireLabDoctor(account);
        LabOrder order = requireOrder(orderId);
        if (!LabOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BusinessException(400, "只有待处理检验申请可以开始检验");
        }
        labDeviceService.start(account, orderId, deviceId);
        order.startProcessing();
        return LabDoctorOrderDetailResponse.of(labOrderRepository.save(order));
    }

    @Transactional
    public LabResultResponse completeLab(DoctorAccount account, LabOrderCompleteRequest request) {
        requireLabDoctor(account);
        validateCompleteRequest(request);
        LabOrder order = requireOrder(request.orderId());
        if (LabOrder.STATUS_COMPLETED.equals(order.getStatus()) || LabOrder.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BusinessException(400, "检验申请已完成，不能重复录入结果");
        }
        labDeviceService.complete(account, order.getId());
        LabResult result = labResultRepository.save(new LabResult(
                order.getPatient(),
                order.getDoctor(),
                order.getDepartment(),
                order.getRegistration(),
                order,
                order.getOrderNo(),
                order.getLabItem().getName(),
                order.getLabItem().getSampleType(),
                LocalDateTime.now(),
                request.resultSummary().trim(),
                trimToEmpty(request.abnormalFlags()),
                request.doctorInterpretation().trim(),
                aiInterpretationService.ensureInterpretation(
                        request.aiInterpretation(),
                        buildContext(order, request.resultSummary(), request.abnormalFlags(), request.doctorInterpretation())
                ),
                "LAB_DOCTOR_ENTRY"
        ));
        order.complete();
        labOrderRepository.save(order);
        return LabResultResponse.of(result);
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretLabResult(DoctorAccount account,
                                                                     ClinicalResultAiInterpretationRequest request) {
        requireLabDoctor(account);
        validateInterpretRequest(request);
        LabOrder order = requireOrder(request.orderId());
        return aiInterpretationService.interpret(buildContext(
                order,
                request.normalizedSummary(),
                request.abnormalFlags(),
                request.doctorInterpretation()
        ));
    }

    @Transactional
    public List<LabOrderResponse> create(DoctorAccount account, LabOrderCreateRequest request) {
        requireOutpatientDoctor(account);
        validateRequest(request);
        Registration registration = registrationRepository.findById(request.registrationId())
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        validateRegistration(account, registration, request.patientId());

        validateWritableVisit(registration);

        List<Long> itemIds = uniqueItemIds(request.itemIds());
        if (itemIds.isEmpty()) {
            throw new BusinessException(400, "请选择检验项目");
        }
        List<LabOrder> orders = new ArrayList<>();
        int index = 1;
        for (Long itemId : itemIds) {
            LabItem item = labItemRepository.findById(itemId)
                    .filter(labItem -> Boolean.TRUE.equals(labItem.getEnabled()))
                    .orElseThrow(() -> new BusinessException(400, "妫€楠岄」鐩笉瀛樺湪鎴栧凡鍋滅敤"));
            if (labOrderRepository.existsByRegistrationIdAndLabItemIdAndStatusNot(
                    registration.getId(), item.getId(), LabOrder.STATUS_CANCELLED)) {
                throw new BusinessException(400, "鏈鎸傚彿宸插紑绔嬭妫€楠岄」鐩紝涓嶈兘閲嶅寮€鍗曪細" + item.getName());
            }
            orders.add(new LabOrder(
                    buildOrderNo(index++),
                    registration.getPatient(),
                    registration.getDoctor(),
                    registration.getDepartment(),
                    registration,
                    item,
                    request.clinicalDiagnosis().trim(),
                    trimToEmpty(request.purpose()),
                    trimToEmpty(request.remark())
            ));
        }
        return labOrderRepository.saveAll(orders).stream()
                .map(LabOrderResponse::of)
                .toList();
    }

    private void requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生可创建检验申请");
        }
        if (account.getLinkedDoctor() == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
    }

    private void requireLabDoctor(DoctorAccount account) {
        if (!"lab".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅检验医生可处理检验申请");
        }
    }

    private LabOrder requireOrder(Long orderId) {
        if (orderId == null) {
            throw new BusinessException(400, "检验申请 ID 不能为空");
        }
        return labOrderRepository.findWithDetailById(orderId)
                .orElseThrow(() -> new BusinessException(404, "妫€楠岀敵璇蜂笉瀛樺湪"));
    }

    private List<LabOrder> findLabDoctorOrders(String status) {
        if (status == null || status.isBlank() || "ACTIVE".equalsIgnoreCase(status)) {
            return labOrderRepository.findByStatusInOrderByCreatedAtDesc(List.of(
                    LabOrder.STATUS_PENDING, LabOrder.STATUS_PROCESSING
            ));
        }
        if ("ALL".equalsIgnoreCase(status)) {
            return labOrderRepository.findAllByOrderByCreatedAtDesc();
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!List.of(
                LabOrder.STATUS_PENDING,
                LabOrder.STATUS_PROCESSING,
                LabOrder.STATUS_COMPLETED,
                LabOrder.STATUS_CANCELLED
        ).contains(normalized)) {
            throw new BusinessException(400, "妫€楠岀敵璇风姸鎬佷笉姝ｇ‘");
        }
        return labOrderRepository.findByStatusOrderByCreatedAtDesc(normalized);
    }

    private boolean matchesKeyword(LabOrder order, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        String normalized = keyword.trim().toLowerCase(Locale.ROOT);
        return contains(order.getOrderNo(), normalized)
                || contains(order.getPatient().getName(), normalized)
                || contains(order.getLabItem().getName(), normalized)
                || contains(order.getLabItem().getCategory(), normalized)
                || contains(order.getClinicalDiagnosis(), normalized);
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private void validateCompleteRequest(LabOrderCompleteRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException(400, "检验申请 ID 不能为空");
        }
        if (request.resultSummary() == null || request.resultSummary().isBlank()) {
            throw new BusinessException(400, "检验结果摘要不能为空");
        }
        if (request.doctorInterpretation() == null || request.doctorInterpretation().isBlank()) {
            throw new BusinessException(400, "鍖荤敓瑙ｈ涓嶈兘涓虹┖");
        }
    }

    private void validateInterpretRequest(ClinicalResultAiInterpretationRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException(400, "检验申请 ID 不能为空");
        }
        if (request.normalizedSummary() == null || request.normalizedSummary().isBlank()) {
            throw new BusinessException(400, "检验结果摘要不能为空");
        }
        if (request.doctorInterpretation() == null || request.doctorInterpretation().isBlank()) {
            throw new BusinessException(400, "鍖荤敓瑙ｈ涓嶈兘涓虹┖");
        }
    }

    private ClinicalResultContext buildContext(LabOrder order,
                                               String resultSummary,
                                               String abnormalFlags,
                                               String doctorInterpretation) {
        return new ClinicalResultContext(
                "检验",
                order.getPatient().getName(),
                order.getPatient().getAge(),
                order.getPatient().getGender(),
                order.getPatient().getAllergyHistory(),
                order.getPatient().getPastHistory(),
                order.getPatient().getCurrentMedication(),
                order.getLabItem().getName(),
                order.getLabItem().getCategory(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                trimToEmpty(resultSummary),
                trimToEmpty(abnormalFlags),
                trimToEmpty(doctorInterpretation)
        );
    }

    private void validateRequest(LabOrderCreateRequest request) {
        if (request == null || request.registrationId() == null) {
            throw new BusinessException(400, "检验申请 ID 不能为空");
        }
        if (request.patientId() == null) {
            throw new BusinessException(400, "检验申请 ID 不能为空");
        }
        if (request.itemIds() == null || request.itemIds().isEmpty()) {
            throw new BusinessException(400, "请选择检验项目");
        }
        if (request.clinicalDiagnosis() == null || request.clinicalDiagnosis().isBlank()) {
            throw new BusinessException(400, "涓村簥璇婃柇涓嶈兘涓虹┖");
        }
    }

    private void validateRegistration(DoctorAccount account, Registration registration, Long patientId) {
        if (!registration.getPatient().getId().equals(patientId)) {
            throw new BusinessException(400, "患者与挂号记录不匹配");
        }
        if (!registration.getDoctor().getId().equals(account.getLinkedDoctor().getId())) {
            throw new BusinessException(403, "无权为该挂号记录开立检验申请");
        }
    }

    private void validateWritableVisit(Registration registration) {
        if ("COMPLETED".equals(registration.getStatus()) || "CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再开立检验申请");
        }
        if (!"IN_PROGRESS".equals(registration.getStatus())) {
            throw new BusinessException(400, "请先开始问诊后再开立检验申请");
        }
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isEmpty()) {
            throw new BusinessException(400, "请先保存正式病历后再开立检验申请");
        }
    }

    private List<Long> uniqueItemIds(List<Long> itemIds) {
        return new LinkedHashSet<>(itemIds).stream()
                .filter(id -> id != null)
                .toList();
    }

    private String buildOrderNo(int index) {
        return "LABO" + LocalDateTime.now().format(ORDER_TIME_FORMAT) + String.format("%02d", index);
    }

    private void notifyLabCompleted(LabOrder order, LabResult result) {
        notificationService.create(
                "PATIENT",
                order.getPatient().getId(),
                "LAB_RESULT_COMPLETED",
                "检验结果已完成",
                order.getLabItem().getName() + " 检验结果已完成，请及时查看。"
        );
        doctorAccountRepository.findFirstByLinkedDoctorIdAndRoleId(order.getDoctor().getId(), "doctor")
                .ifPresent(account -> notificationService.create(
                        "DOCTOR",
                        account.getId(),
                        "LAB_RESULT_COMPLETED",
                        "检验结果已回流",
                        "患者 " + order.getPatient().getName() + " 的 " + order.getLabItem().getName() + " 检验结果已完成。"
                ));
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}

