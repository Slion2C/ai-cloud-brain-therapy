package com.cloudbrain.examorder.service;

import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.clinicalai.service.ClinicalResultAiInterpretationService;
import com.cloudbrain.clinicalai.service.ClinicalResultContext;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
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
public class ExamOrderService {

    private static final DateTimeFormatter ORDER_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ExamOrderRepository examOrderRepository;
    private final ExamItemRepository examItemRepository;
    private final RegistrationRepository registrationRepository;
    private final ExamResultRepository examResultRepository;
    private final ClinicalResultAiInterpretationService aiInterpretationService;
    private final MedicalRecordRepository medicalRecordRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final NotificationService notificationService;

    public ExamOrderService(ExamOrderRepository examOrderRepository,
                            ExamItemRepository examItemRepository,
                            RegistrationRepository registrationRepository,
                            ExamResultRepository examResultRepository,
                            ClinicalResultAiInterpretationService aiInterpretationService,
                            MedicalRecordRepository medicalRecordRepository,
                            DoctorAccountRepository doctorAccountRepository,
                            NotificationService notificationService) {
        this.examOrderRepository = examOrderRepository;
        this.examItemRepository = examItemRepository;
        this.registrationRepository = registrationRepository;
        this.examResultRepository = examResultRepository;
        this.aiInterpretationService = aiInterpretationService;
        this.medicalRecordRepository = medicalRecordRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<ExamOrderResponse> doctorList(DoctorAccount account, Long patientId) {
        requireOutpatientDoctor(account);
        Long doctorId = account.getLinkedDoctor().getId();
        return examOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctorId).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .map(ExamOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DoctorExamResultResponse> doctorResultList(DoctorAccount account, Long patientId, Long registrationId) {
        requireOutpatientDoctor(account);
        Long doctorId = account.getLinkedDoctor().getId();
        return examOrderRepository.findByDoctorIdOrderByCreatedAtDesc(doctorId).stream()
                .filter(order -> patientId == null || order.getPatient().getId().equals(patientId))
                .filter(order -> registrationId == null || order.getRegistration().getId().equals(registrationId))
                .map(order -> DoctorExamResultResponse.of(
                        order,
                        examResultRepository.findByExamNo(order.getOrderNo()).orElse(null)
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExamOrderResponse> examDoctorList(DoctorAccount account, String status, String keyword) {
        requireExamDoctor(account);
        return findExamDoctorOrders(status).stream()
                .filter(order -> matchesKeyword(order, keyword))
                .map(ExamOrderResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExamDoctorOrderDetailResponse examDoctorDetail(DoctorAccount account, Long orderId) {
        requireExamDoctor(account);
        return ExamDoctorOrderDetailResponse.of(requireOrder(orderId));
    }

    @Transactional
    public ExamOrderResponse startExam(DoctorAccount account, Long orderId) {
        requireExamDoctor(account);
        ExamOrder order = requireOrder(orderId);
        if (!ExamOrder.STATUS_PENDING.equals(order.getStatus())) {
            throw new BusinessException(400, "只有待处理检查申请可以开始检查");
        }
        order.startProcessing();
        return ExamOrderResponse.of(examOrderRepository.save(order));
    }

    @Transactional
    public ExamResultResponse completeExam(DoctorAccount account, ExamOrderCompleteRequest request) {
        requireExamDoctor(account);
        validateCompleteRequest(request);
        ExamOrder order = requireOrder(request.orderId());
        if (ExamOrder.STATUS_COMPLETED.equals(order.getStatus())) {
            throw new BusinessException(400, "检查申请已完成，不能重复录入结果");
        }
        if (ExamOrder.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BusinessException(400, "检查申请已取消，不能录入结果");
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
                request.summary().trim(),
                trimToEmpty(request.abnormalFlags()),
                request.doctorInterpretation().trim(),
                aiInterpretationService.ensureInterpretation(
                        request.aiInterpretation(),
                        buildContext(order, request.summary(), request.abnormalFlags(), request.doctorInterpretation())
                ),
                "EXAM_DOCTOR_ENTRY"
        );
        ExamResult saved = examResultRepository.save(result);
        order.complete();
        examOrderRepository.save(order);
        return ExamResultResponse.of(saved);
    }

    @Transactional(readOnly = true)
    public ClinicalResultAiInterpretationResponse interpretExamResult(DoctorAccount account,
                                                                      ClinicalResultAiInterpretationRequest request) {
        requireExamDoctor(account);
        validateInterpretRequest(request);
        ExamOrder order = requireOrder(request.orderId());
        return aiInterpretationService.interpret(buildContext(
                order,
                request.normalizedSummary(),
                request.abnormalFlags(),
                request.doctorInterpretation()
        ));
    }

    @Transactional
    public List<ExamOrderResponse> create(DoctorAccount account, ExamOrderCreateRequest request) {
        requireOutpatientDoctor(account);
        validateRequest(request);
        Registration registration = registrationRepository.findById(request.registrationId())
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        validateRegistration(account, registration, request.patientId());

        validateWritableVisit(registration);

        List<Long> itemIds = uniqueItemIds(request.itemIds());
        if (itemIds.isEmpty()) {
            throw new BusinessException(400, "请选择检查项目");
        }
        List<ExamOrder> orders = new ArrayList<>();
        int index = 1;
        for (Long itemId : itemIds) {
            ExamItem item = examItemRepository.findById(itemId)
                    .filter(examItem -> Boolean.TRUE.equals(examItem.getEnabled()))
                    .orElseThrow(() -> new BusinessException(400, "妫€鏌ラ」鐩笉瀛樺湪鎴栧凡鍋滅敤"));
            if (examOrderRepository.existsByRegistrationIdAndExamItemIdAndStatusNot(
                    registration.getId(), item.getId(), ExamOrder.STATUS_CANCELLED)) {
                throw new BusinessException(400, "鏈鎸傚彿宸插紑绔嬭妫€鏌ラ」鐩紝涓嶈兘閲嶅寮€鍗曪細" + item.getName());
            }
            orders.add(new ExamOrder(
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
        return examOrderRepository.saveAll(orders).stream()
                .map(ExamOrderResponse::of)
                .toList();
    }

    private void requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生可创建检查申请");
        }
        if (account.getLinkedDoctor() == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
    }

    private void requireExamDoctor(DoctorAccount account) {
        if (!"exam".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅检查医生可处理检查申请");
        }
    }

    private ExamOrder requireOrder(Long orderId) {
        if (orderId == null) {
            throw new BusinessException(400, "检查申请 ID 不能为空");
        }
        return examOrderRepository.findWithDetailById(orderId)
                .orElseThrow(() -> new BusinessException(404, "妫€鏌ョ敵璇蜂笉瀛樺湪"));
    }

    private List<ExamOrder> findExamDoctorOrders(String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (normalized.isBlank() || "ACTIVE".equals(normalized)) {
            return examOrderRepository.findByStatusInOrderByCreatedAtDesc(
                    List.of(ExamOrder.STATUS_PENDING, ExamOrder.STATUS_PROCESSING)
            );
        }
        if ("ALL".equals(normalized)) {
            return examOrderRepository.findAllByOrderByCreatedAtDesc();
        }
        if (!List.of(ExamOrder.STATUS_PENDING, ExamOrder.STATUS_PROCESSING, ExamOrder.STATUS_COMPLETED, ExamOrder.STATUS_CANCELLED)
                .contains(normalized)) {
            throw new BusinessException(400, "妫€鏌ョ敵璇风姸鎬佷笉姝ｇ‘");
        }
        return examOrderRepository.findByStatusOrderByCreatedAtDesc(normalized);
    }

    private boolean matchesKeyword(ExamOrder order, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        String value = keyword.trim().toLowerCase(Locale.ROOT);
        return contains(order.getPatient().getName(), value)
                || contains(order.getOrderNo(), value)
                || contains(order.getExamItem().getName(), value)
                || contains(order.getClinicalDiagnosis(), value);
    }

    private boolean contains(String source, String keyword) {
        return source != null && source.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private void validateCompleteRequest(ExamOrderCompleteRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException(400, "检查申请 ID 不能为空");
        }
        if (request.summary() == null || request.summary().isBlank()) {
            throw new BusinessException(400, "检查结果摘要不能为空");
        }
        if (request.doctorInterpretation() == null || request.doctorInterpretation().isBlank()) {
            throw new BusinessException(400, "鍖荤敓瑙ｈ涓嶈兘涓虹┖");
        }
    }

    private void validateInterpretRequest(ClinicalResultAiInterpretationRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException(400, "检查申请 ID 不能为空");
        }
        if (request.normalizedSummary() == null || request.normalizedSummary().isBlank()) {
            throw new BusinessException(400, "检查结果摘要不能为空");
        }
        if (request.doctorInterpretation() == null || request.doctorInterpretation().isBlank()) {
            throw new BusinessException(400, "鍖荤敓瑙ｈ涓嶈兘涓虹┖");
        }
    }

    private ClinicalResultContext buildContext(ExamOrder order,
                                               String summary,
                                               String abnormalFlags,
                                               String doctorInterpretation) {
        return new ClinicalResultContext(
                "检查",
                order.getPatient().getName(),
                order.getPatient().getAge(),
                order.getPatient().getGender(),
                order.getPatient().getAllergyHistory(),
                order.getPatient().getPastHistory(),
                order.getPatient().getCurrentMedication(),
                order.getExamItem().getName(),
                order.getExamItem().getCategory(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                trimToEmpty(summary),
                trimToEmpty(abnormalFlags),
                trimToEmpty(doctorInterpretation)
        );
    }

    private void validateRequest(ExamOrderCreateRequest request) {
        if (request == null || request.registrationId() == null) {
            throw new BusinessException(400, "检查申请 ID 不能为空");
        }
        if (request.patientId() == null) {
            throw new BusinessException(400, "检查申请 ID 不能为空");
        }
        if (request.itemIds() == null || request.itemIds().isEmpty()) {
            throw new BusinessException(400, "请选择检查项目");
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
            throw new BusinessException(403, "无权为该挂号记录开立检查申请");
        }
    }

    private void validateWritableVisit(Registration registration) {
        if ("COMPLETED".equals(registration.getStatus()) || "CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再开立检查申请");
        }
        if (!"IN_PROGRESS".equals(registration.getStatus())) {
            throw new BusinessException(400, "请先开始问诊后再开立检查申请");
        }
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isEmpty()) {
            throw new BusinessException(400, "请先保存正式病历后再开立检查申请");
        }
    }

    private List<Long> uniqueItemIds(List<Long> itemIds) {
        return new LinkedHashSet<>(itemIds).stream()
                .filter(id -> id != null)
                .toList();
    }

    private String buildOrderNo(int index) {
        return "EXO" + LocalDateTime.now().format(ORDER_TIME_FORMAT) + String.format("%02d", index);
    }

    private void notifyExamCompleted(ExamOrder order, ExamResult result) {
        notificationService.create(
                "PATIENT",
                order.getPatient().getId(),
                "EXAM_RESULT_COMPLETED",
                "检查结果已完成",
                order.getExamItem().getName() + " 检查结果已完成，请及时查看。"
        );
        doctorAccountRepository.findFirstByLinkedDoctorIdAndRoleId(order.getDoctor().getId(), "doctor")
                .ifPresent(account -> notificationService.create(
                        "DOCTOR",
                        account.getId(),
                        "EXAM_RESULT_COMPLETED",
                        "检查结果已回流",
                        "患者 " + order.getPatient().getName() + " 的 " + order.getExamItem().getName() + " 检查结果已完成。"
                ));
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}

