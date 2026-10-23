package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.QueueEstimateResponse;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

@Service
public class RegistrationService {

    private static final int DEFAULT_INTERVAL_MINUTES = 8;
    private static final Set<String> ACTIVE_STATUSES = Set.of("PENDING", "CHECKED_IN", "IN_PROGRESS");

    private final RegistrationRepository registrationRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;

    public RegistrationService(RegistrationRepository registrationRepository,
                               DepartmentRepository departmentRepository,
                               DoctorRepository doctorRepository) {
        this.registrationRepository = registrationRepository;
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
    }

    @Transactional(readOnly = true)
    public QueueEstimateResponse estimate(Long doctorId, String visitDate, String timeSlot) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        LocalDate date = parseDate(visitDate);
        int interval = averageCallIntervalMinutes(doctor.getId());
        int queueAhead = (int) registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                doctor.getId(), date, timeSlot, ACTIVE_STATUSES
        );
        int waitMinutes = queueAhead * interval;
        LocalDateTime start = baseDateTime(date, timeSlot).plusMinutes(waitMinutes);
        return new QueueEstimateResponse(doctor.getId(), date.toString(), timeSlot, queueAhead, interval, waitMinutes, start);
    }

    @Transactional
    public RegistrationResponse create(Patient patient, RegistrationCreateRequest request) {
        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        Doctor doctor = doctorRepository.findById(request.doctorId())
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        if (!doctor.getDepartment().getId().equals(department.getId())) {
            throw new BusinessException("医生不属于所选科室");
        }
        LocalDate date = parseDate(request.visitDate());
        QueueEstimateResponse estimate = estimate(doctor.getId(), date.toString(), request.timeSlot());
        long sameSlotCount = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(
                doctor.getId(), date, request.timeSlot()
        );
        String queueNo = "A" + String.format("%03d", sameSlotCount + 1);
        Registration registration = new Registration(
                generateRegistrationNo(),
                patient,
                department,
                doctor,
                date,
                request.timeSlot(),
                request.symptomDescription(),
                queueNo,
                estimate.queueAheadCount(),
                estimate.estimatedWaitMinutes(),
                estimate.estimatedStartTime(),
                request.paymentMethod(),
                floorFor(department.getName()),
                roomFor(department.getName(), doctor.getId())
        );
        return RegistrationResponse.of(registrationRepository.save(registration));
    }

    @Transactional(readOnly = true)
    public RegistrationResponse detail(Patient patient, Long registrationId) {
        Registration registration = requireOwnedRegistration(patient, registrationId);
        return RegistrationResponse.of(registration);
    }

    @Transactional(readOnly = true)
    public List<RegistrationResponse> list(Patient patient) {
        return registrationRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .map(RegistrationResponse::of)
                .toList();
    }

    @Transactional
    public RegistrationResponse cancel(Patient patient, Long registrationId) {
        Registration registration = requireOwnedRegistration(patient, registrationId);
        if (!"PENDING".equals(registration.getStatus())) {
            throw new BusinessException("只有待就诊挂号可以取消");
        }
        registration.cancel();
        return RegistrationResponse.of(registration);
    }

    private Registration requireOwnedRegistration(Patient patient, Long registrationId) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        if (!registration.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该挂号记录");
        }
        return registration;
    }

    private int averageCallIntervalMinutes(Long doctorId) {
        List<Registration> completed = registrationRepository
                .findTop20ByDoctorIdAndCalledAtIsNotNullAndCompletedAtIsNotNullOrderByCompletedAtDesc(doctorId);
        if (completed.isEmpty()) {
            return DEFAULT_INTERVAL_MINUTES;
        }
        double average = completed.stream()
                .mapToLong(registration -> Duration.between(registration.getCalledAt(), registration.getCompletedAt()).toMinutes())
                .filter(minutes -> minutes > 0)
                .average()
                .orElse(DEFAULT_INTERVAL_MINUTES);
        return Math.max(1, (int) Math.round(average));
    }

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new BusinessException("就诊日期格式错误");
        }
    }

    private LocalDateTime baseDateTime(LocalDate date, String timeSlot) {
        try {
            return LocalDateTime.of(date, LocalTime.parse(timeSlot));
        } catch (Exception exception) {
            throw new BusinessException("就诊时间格式错误");
        }
    }

    private String generateRegistrationNo() {
        return "REG" + LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private String floorFor(String departmentName) {
        if (departmentName.contains("神经")) return "门诊楼 4 层";
        if (departmentName.contains("消化")) return "门诊楼 2 层";
        return "门诊楼 3 层";
    }

    private String roomFor(String departmentName, Long doctorId) {
        int roomNo = 300 + Math.toIntExact((doctorId % 20) + 1);
        if (departmentName.contains("神经")) roomNo = 400 + Math.toIntExact((doctorId % 20) + 1);
        if (departmentName.contains("消化")) roomNo = 200 + Math.toIntExact((doctorId % 20) + 1);
        return roomNo + " 诊室";
    }
}
