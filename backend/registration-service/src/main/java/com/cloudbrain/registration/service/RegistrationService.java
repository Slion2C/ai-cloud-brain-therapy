package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.triage.TriageContracts;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.dto.DoctorDetailResponse;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.domain.DoctorScheduleSlot;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.cloudbrain.registration.dto.QueueEstimateResponse;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.dto.RegistrationRescheduleRequest;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private static final int DEFAULT_INTERVAL_MINUTES = 8;
    private static final int SLOT_QUERY_BATCH = 500;
    /** Dates further out are still read from MySQL, but they are not stored in Redis. */
    static final int CACHE_WINDOW_DAYS = 31;
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> ACTIVE_STATUSES = Set.of("PENDING", "CHECKED_IN", "IN_PROGRESS");

    private final RegistrationRepository registrationRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final DoctorScheduleSlotRepository doctorScheduleSlotRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final AiInternalClient aiInternalClient;
    private final ScheduleAvailabilityCache scheduleCache;
    private final Clock clinicClock;

    @Autowired
    public RegistrationService(RegistrationRepository registrationRepository,
                               DoctorScheduleRepository doctorScheduleRepository,
                               DoctorScheduleSlotRepository doctorScheduleSlotRepository,
                               DepartmentRepository departmentRepository,
                               DoctorRepository doctorRepository,
                               AiInternalClient aiInternalClient,
                               ScheduleAvailabilityCache scheduleCache,
                               Clock clinicClock) {
        this.registrationRepository = registrationRepository;
        this.doctorScheduleRepository = doctorScheduleRepository;
        this.doctorScheduleSlotRepository = doctorScheduleSlotRepository;
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
        this.aiInternalClient = aiInternalClient;
        this.scheduleCache = scheduleCache;
        this.clinicClock = clinicClock == null ? Clock.system(CLINIC_ZONE) : clinicClock;
    }

    /** Without triage handoff (tests). */
    public RegistrationService(RegistrationRepository registrationRepository,
                               DoctorScheduleRepository doctorScheduleRepository,
                               DoctorScheduleSlotRepository doctorScheduleSlotRepository,
                               DepartmentRepository departmentRepository,
                               DoctorRepository doctorRepository) {
        this(registrationRepository, doctorScheduleRepository, doctorScheduleSlotRepository,
                departmentRepository, doctorRepository, null, null, Clock.system(CLINIC_ZONE));
    }

    /**
     * The confirmed triage the patient booked from, or null. It must belong to this patient and be confirmed; any
     * failure only means the doctor sees no triage, never a failed booking.
     */
    TriageContracts.Handoff confirmedTriage(Patient patient, Long triageId) {
        if (triageId == null || aiInternalClient == null) return null;
        try {
            List<TriageContracts.Handoff> found = aiInternalClient.triageHandoffs(List.of(new TriageContracts.Ref(triageId, patient.getId())));
            return found == null ? null : found.stream().filter(h -> triageId.equals(h.triageId()) && h.confirmed()).findFirst().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public DoctorDetailResponse doctorDetail(Long doctorId, String visitDate) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        if (!Boolean.TRUE.equals(doctor.getEnabled())) {
            throw new BusinessException(400, "医生当前不可预约");
        }
        LocalDate date = visitDate == null || visitDate.isBlank() ? null : parseDate(visitDate);
        List<DoctorScheduleSlot> slots = date == null
                ? List.of()
                : doctorScheduleSlotRepository.findByDoctorIdAndSchedule_ScheduleDateOrderBySlotStartTimeAsc(doctorId, date)
                .stream()
                .filter(slot -> slot.getSchedule() != null)
                .filter(slot -> Boolean.TRUE.equals(slot.getEnabled()))
                .filter(slot -> Boolean.TRUE.equals(slot.getSchedule().getEnabled()))
                .toList();
        long queueCount = date == null ? 0 : registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(doctorId, date).stream()
                .filter(registration -> ACTIVE_STATUSES.contains(registration.getStatus()))
                .count();
        return DoctorDetailResponse.of(doctor, queueCount, queueCount * averageCallIntervalMinutes(doctorId), slots);
    }

    @Transactional(readOnly = true)
    public List<AvailableScheduleResponse> availableSchedules(Long departmentId, String visitDate) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        LocalDate date = parseDate(visitDate);
        LocalDate today = LocalDate.now(clinicClock);
        if (date.isBefore(today) || !Boolean.TRUE.equals(department.getEnabled())) {
            return List.of();
        }
        boolean cacheable = !date.isAfter(today.plusDays(CACHE_WINDOW_DAYS));
        if (cacheable) {
            Optional<List<AvailableScheduleResponse>> cached = readScheduleCache(departmentId, date);
            if (cached.isPresent()) {
                return applyCurrentTimeFilter(cached.get(), date);
            }
        }
        List<AvailableScheduleResponse> loaded = loadAvailableSchedules(departmentId, date);
        if (cacheable) {
            writeScheduleCache(departmentId, date, loaded);
        }
        return applyCurrentTimeFilter(loaded, date);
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
        ensureProfileComplete(patient);
        // Looked up before any quota is taken so the remote call holds no schedule row.
        TriageContracts.Handoff triage = confirmedTriage(patient, request.triageId());
        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        Doctor doctor = doctorRepository.findById(request.doctorId())
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        if (doctor.getDepartment() == null || !doctor.getDepartment().getId().equals(department.getId())) {
            throw new BusinessException("医生不属于所选科室");
        }

        LocalDate date = parseDate(request.visitDate());
        if (date.isBefore(LocalDate.now(clinicClock))) throw new BusinessException(400, "不能预约过去的日期");
        if (!Boolean.TRUE.equals(department.getEnabled()) || !Boolean.TRUE.equals(doctor.getEnabled())) {
            throw new BusinessException(400, "所选科室或医生当前不可预约");
        }
        DoctorScheduleSlot slot = resolveSlot(doctor.getId(), date, request);
        DoctorSchedule schedule = slot.getSchedule();
        if (request.scheduleId() != null && !request.scheduleId().equals(schedule.getId())) {
            throw new BusinessException(400, "所选时间段与排班不匹配，请重新选择");
        }
        if (!doctor.getId().equals(schedule.getDoctor().getId())) {
            throw new BusinessException(400, "所选时间段不属于当前医生");
        }
        if (!date.equals(schedule.getScheduleDate())) {
            throw new BusinessException(400, "所选时间段不属于当前就诊日期");
        }
        if (!LocalDateTime.of(date, slot.getSlotEndTime()).isAfter(LocalDateTime.now(clinicClock))) {
            throw new BusinessException(400, "所选时间段已结束，请重新选择");
        }

        String concreteTimeSlot = slot.getSlotStartTime() + "-" + slot.getSlotEndTime();
        schedule.occupyQuota();
        slot.occupyQuota();

        QueueEstimateResponse estimate = estimate(doctor.getId(), date.toString(), concreteTimeSlot);
        long sameSlotCount = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(
                doctor.getId(), date, concreteTimeSlot
        );
        String queueNo = "A" + String.format("%03d", sameSlotCount + 1);
        Registration registration = new Registration(
                generateRegistrationNo(),
                patient,
                department,
                doctor,
                schedule,
                slot,
                date,
                concreteTimeSlot,
                symptomFor(request.symptomDescription(), triage),
                queueNo,
                estimate.queueAheadCount(),
                estimate.estimatedWaitMinutes(),
                estimate.estimatedStartTime(),
                request.paymentMethod(),
                floorFor(department.getName()),
                roomFor(department.getName(), doctor.getId())
        );
        if (triage != null) registration.linkTriage(triage.triageId());
        doctorScheduleRepository.save(schedule);
        doctorScheduleSlotRepository.save(slot);
        RegistrationResponse response = RegistrationResponse.of(registrationRepository.save(registration));
        evictScheduleCache(department.getId(), date);
        return response;
    }

    @Transactional(readOnly = true)
    public RegistrationResponse detail(Patient patient, Long registrationId) {
        Registration registration = requireOwnedRegistration(patient, registrationId);
        if (!ACTIVE_STATUSES.contains(registration.getStatus())) {
            return RegistrationResponse.of(registration, null, null, null);
        }
        int ahead = "IN_PROGRESS".equals(registration.getStatus()) ? 0 : (int) registrationRepository
                .findByDoctorIdAndVisitDateOrderByQueueNoAsc(registration.getDoctor().getId(), registration.getVisitDate())
                .stream()
                .filter(other -> !other.getId().equals(registration.getId()))
                .filter(other -> registration.getTimeSlot().equals(other.getTimeSlot()))
                .filter(other -> "IN_PROGRESS".equals(other.getStatus()) || ("PENDING".equals(other.getStatus())
                        && (other.getCreatedAt().isBefore(registration.getCreatedAt())
                        || (other.getCreatedAt().equals(registration.getCreatedAt()) && other.getId() < registration.getId()))))
                .count();
        int wait = ahead * averageCallIntervalMinutes(registration.getDoctor().getId());
        LocalDateTime base = baseDateTime(registration.getVisitDate(), registration.getTimeSlot());
        LocalDateTime now = LocalDateTime.now(clinicClock);
        return RegistrationResponse.of(registration, ahead, wait, (base.isAfter(now) ? base : now).plusMinutes(wait));
    }

    @Transactional
    public RegistrationResponse checkIn(Patient patient, Long registrationId) {
        Registration registration = requireOwnedRegistration(patient, registrationId);
        if (!"PENDING".equals(registration.getStatus())) {
            throw new BusinessException(409, "当前预约状态不能签到");
        }
        if (registration.getVisitDate().isBefore(LocalDate.now(clinicClock))) {
            throw new BusinessException(409, "预约日期已过，不能签到");
        }
        registration.checkIn();
        return RegistrationResponse.of(registrationRepository.save(registration));
    }

    @Transactional
    public RegistrationResponse reschedule(Patient patient, Long registrationId, RegistrationRescheduleRequest request) {
        ensureProfileComplete(patient);
        Registration registration = requireOwnedRegistration(patient, registrationId);
        if (request == null) throw new BusinessException(400, "改期信息不能为空");
        LocalDate date = parseDate(request.visitDate());
        if (date.isBefore(LocalDate.now(clinicClock))) throw new BusinessException(400, "不能改期到过去的日期");
        DoctorScheduleSlot next = resolveSlot(registration.getDoctor().getId(), date,
                new RegistrationCreateRequest(registration.getDepartment().getId(), registration.getDoctor().getId(),
                        request.scheduleId(), request.slotId(), request.visitDate(), request.timeSlot(),
                        registration.getSymptomDescription(), registration.getPaymentMethod()));
        DoctorSchedule nextSchedule = next.getSchedule();
        if (nextSchedule == null || !date.equals(nextSchedule.getScheduleDate())
                || nextSchedule.getDoctor() == null || !registration.getDoctor().getId().equals(nextSchedule.getDoctor().getId())) {
            throw new BusinessException(400, "所选时段与当前医生排班不匹配");
        }
        if (next == registration.getSlot()) throw new BusinessException(400, "请选择新的就诊时段");
        if (!Boolean.TRUE.equals(next.getEnabled()) || next.getLeftVisitCount() == null || next.getLeftVisitCount() <= 0) {
            throw new BusinessException(409, "所选时段已无号源");
        }
        LocalDate previousDate = registration.getVisitDate();
        Long departmentId = registration.getDepartment() == null ? null : registration.getDepartment().getId();
        int interval = averageCallIntervalMinutes(registration.getDoctor().getId());
        int ahead = (int) registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                registration.getDoctor().getId(), date, request.timeSlot(), ACTIVE_STATUSES);
        if (registration.getSlot() != null) registration.getSlot().releaseQuota();
        if (registration.getSchedule() != null) registration.getSchedule().releaseQuota();
        nextSchedule.occupyQuota();
        next.occupyQuota();
        registration.reschedule(nextSchedule, next, date, request.timeSlot(), ahead, ahead * interval,
                baseDateTime(date, request.timeSlot()).plusMinutes(ahead * interval),
                floorFor(registration.getDepartment().getName()), roomFor(registration.getDepartment().getName(), registration.getDoctor().getId()));
        RegistrationResponse response = RegistrationResponse.of(registrationRepository.save(registration), ahead, ahead * interval,
                baseDateTime(date, request.timeSlot()).plusMinutes(ahead * interval));
        evictScheduleCache(departmentId, previousDate, date);
        return response;
    }

    private void ensureProfileComplete(Patient patient) {
        if (patient != null && !patient.isProfileCompleted()) {
            throw new BusinessException(409, "请先完善患者信息后再预约就诊");
        }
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
        if (registration.getSchedule() != null) {
            registration.getSchedule().releaseQuota();
            doctorScheduleRepository.save(registration.getSchedule());
        } else {
            doctorScheduleRepository
                    .findByDoctorIdAndScheduleDateAndTimeSlot(registration.getDoctor().getId(),
                            registration.getVisitDate(), registration.getTimeSlot())
                    .ifPresent(schedule -> {
                        schedule.releaseQuota();
                        doctorScheduleRepository.save(schedule);
                    });
        }
        if (registration.getSlot() != null) {
            registration.getSlot().releaseQuota();
            doctorScheduleSlotRepository.save(registration.getSlot());
        }
        Long departmentId = registration.getDepartment() == null ? null : registration.getDepartment().getId();
        evictScheduleCache(departmentId, registration.getVisitDate());
        return RegistrationResponse.of(registration);
    }

    private Optional<List<AvailableScheduleResponse>> readScheduleCache(Long departmentId, LocalDate date) {
        if (scheduleCache == null) {
            return Optional.empty();
        }
        try {
            return scheduleCache.get(departmentId, date);
        } catch (RuntimeException ex) {
            log.warn("schedule cache read failed departmentId={} date={} cause={}",
                    departmentId, date, ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private void writeScheduleCache(Long departmentId, LocalDate date, List<AvailableScheduleResponse> schedules) {
        if (scheduleCache == null) {
            return;
        }
        try {
            scheduleCache.put(departmentId, date, schedules);
        } catch (RuntimeException ex) {
            log.warn("schedule cache write failed departmentId={} date={} cause={}",
                    departmentId, date, ex.getClass().getSimpleName());
        }
    }

    private void evictScheduleCache(Long departmentId, LocalDate... dates) {
        if (scheduleCache == null || departmentId == null || dates == null) {
            return;
        }
        Set<LocalDate> unique = new LinkedHashSet<>();
        for (LocalDate date : dates) {
            if (date != null && unique.add(date)) {
                try {
                    scheduleCache.evictAfterCommit(departmentId, date);
                } catch (RuntimeException ex) {
                    log.warn("schedule cache evict failed departmentId={} date={} cause={}",
                            departmentId, date, ex.getClass().getSimpleName());
                }
            }
        }
    }

    private List<AvailableScheduleResponse> loadAvailableSchedules(Long departmentId, LocalDate date) {
        List<DoctorSchedule> schedules = doctorScheduleRepository.findAvailableByDepartmentAndDate(departmentId, date)
                .stream()
                .filter(schedule -> schedule.getDoctor() != null)
                .filter(schedule -> schedule.getDoctor().getDepartment() != null)
                .filter(schedule -> departmentId.equals(schedule.getDoctor().getDepartment().getId()))
                .filter(schedule -> Boolean.TRUE.equals(schedule.getEnabled()))
                .filter(schedule -> Boolean.TRUE.equals(schedule.getDoctor().getEnabled()))
                .filter(schedule -> schedule.getLeftVisitCount() != null && schedule.getLeftVisitCount() > 0)
                .toList();
        if (schedules.isEmpty()) {
            return List.of();
        }
        List<Long> scheduleIds = schedules.stream().map(DoctorSchedule::getId).filter(id -> id != null).toList();
        Map<Long, List<DoctorScheduleSlot>> slotsBySchedule = new LinkedHashMap<>();
        for (DoctorScheduleSlot slot : loadBookableSlots(scheduleIds)) {
            if (slot.getSchedule() == null || slot.getSchedule().getId() == null) {
                continue;
            }
            if (!Boolean.TRUE.equals(slot.getEnabled())
                    || slot.getLeftVisitCount() == null
                    || slot.getLeftVisitCount() <= 0) {
                continue;
            }
            slotsBySchedule.computeIfAbsent(slot.getSchedule().getId(), ignored -> new ArrayList<>()).add(slot);
        }
        return schedules.stream()
                .map(schedule -> {
                    List<DoctorScheduleSlot> slots = new ArrayList<>(
                            slotsBySchedule.getOrDefault(schedule.getId(), List.of()));
                    slots.sort(Comparator.comparing(DoctorScheduleSlot::getSlotStartTime,
                            Comparator.nullsLast(Comparator.naturalOrder())));
                    return AvailableScheduleResponse.from(schedule, slots);
                })
                .toList();
    }

    private List<DoctorScheduleSlot> loadBookableSlots(List<Long> scheduleIds) {
        if (scheduleIds.isEmpty()) {
            return List.of();
        }
        List<DoctorScheduleSlot> slots = new ArrayList<>();
        for (int offset = 0; offset < scheduleIds.size(); offset += SLOT_QUERY_BATCH) {
            List<Long> batch = scheduleIds.subList(offset, Math.min(offset + SLOT_QUERY_BATCH, scheduleIds.size()));
            slots.addAll(doctorScheduleSlotRepository.findBookableByScheduleIdIn(batch));
        }
        return slots;
    }

    private List<AvailableScheduleResponse> applyCurrentTimeFilter(List<AvailableScheduleResponse> schedules,
                                                                   LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clinicClock);
        List<AvailableScheduleResponse> visible = new ArrayList<>(schedules.size());
        for (AvailableScheduleResponse schedule : schedules) {
            List<AvailableScheduleResponse.ScheduleSlotResponse> slots = schedule.slots() == null
                    ? List.of()
                    : schedule.slots().stream()
                    .filter(slot -> slot.slotEndTime() != null
                            && LocalDateTime.of(date, slot.slotEndTime()).isAfter(now))
                    .toList();
            if (schedule.slots() != null && slots.size() == schedule.slots().size()) {
                visible.add(schedule);
            } else {
                visible.add(copyWithSlots(schedule, slots));
            }
        }
        return List.copyOf(visible);
    }

    private static AvailableScheduleResponse copyWithSlots(AvailableScheduleResponse schedule,
                                                           List<AvailableScheduleResponse.ScheduleSlotResponse> slots) {
        return new AvailableScheduleResponse(
                schedule.scheduleId(),
                schedule.doctorId(),
                schedule.doctorName(),
                schedule.departmentId(),
                schedule.departmentName(),
                schedule.title(),
                schedule.specialty(),
                schedule.scheduleDate(),
                schedule.timeSlot(),
                schedule.shiftType(),
                schedule.startTime(),
                schedule.endTime(),
                schedule.totalQuota(),
                schedule.leftQuota(),
                schedule.maxVisitCount(),
                schedule.leftVisitCount(),
                schedule.status(),
                slots
        );
    }

    private DoctorScheduleSlot resolveSlot(Long doctorId, LocalDate date, RegistrationCreateRequest request) {
        if (request.slotId() != null) {
            return doctorScheduleSlotRepository.findById(request.slotId())
                    .orElseThrow(() -> new BusinessException(400, "所选小时间段不存在"));
        }
        if (request.scheduleId() != null) {
            DoctorSchedule schedule = doctorScheduleRepository.findById(request.scheduleId())
                    .orElseThrow(() -> new BusinessException(400, "所选排班不存在"));
            return resolveCompatibleSlotFromSchedule(schedule, request.timeSlot());
        }
        return resolveCompatibleSlotByLegacyTimeSlot(doctorId, date, request.timeSlot());
    }

    private DoctorScheduleSlot resolveCompatibleSlotFromSchedule(DoctorSchedule schedule, String timeSlot) {
        LocalTime start = parseTimeSlotStart(timeSlot);
        LocalTime end = parseTimeSlotEnd(timeSlot, start);
        return doctorScheduleSlotRepository.findByScheduleIdAndSlotStartTimeAndSlotEndTime(schedule.getId(), start, end)
                .orElseGet(() -> firstAvailableSlot(schedule));
    }

    private DoctorScheduleSlot resolveCompatibleSlotByLegacyTimeSlot(Long doctorId, LocalDate date, String timeSlot) {
        LocalTime start = parseTimeSlotStart(timeSlot);
        LocalTime end = parseTimeSlotEnd(timeSlot, start);
        DoctorSchedule schedule = doctorScheduleRepository
                .findByDoctorIdAndScheduleDateAndShiftType(doctorId, date, start.isBefore(LocalTime.NOON) ? "AM" : "PM")
                .or(() -> doctorScheduleRepository.findByDoctorIdAndScheduleDateAndTimeSlot(doctorId, date, timeSlot))
                .orElseThrow(() -> new BusinessException(400, "该医生当前日期暂无排班"));
        return doctorScheduleSlotRepository.findByScheduleIdAndSlotStartTimeAndSlotEndTime(schedule.getId(), start, end)
                .orElseGet(() -> firstAvailableSlot(schedule));
    }

    private DoctorScheduleSlot firstAvailableSlot(DoctorSchedule schedule) {
        return doctorScheduleSlotRepository.findByScheduleIdOrderBySlotStartTimeAsc(schedule.getId()).stream()
                .filter(slot -> Boolean.TRUE.equals(slot.getEnabled()))
                .filter(slot -> slot.getLeftVisitCount() != null && slot.getLeftVisitCount() > 0)
                .min(Comparator.comparing(DoctorScheduleSlot::getSlotStartTime))
                .orElseThrow(() -> new BusinessException(400, "该排班下暂无可用小时间段号源"));
    }

    private DoctorScheduleSlot resolveSlotFromSchedule(DoctorSchedule schedule, String timeSlot) {
        LocalTime start = parseTimeSlotStart(timeSlot);
        LocalTime end = parseTimeSlotEnd(timeSlot, start);
        return doctorScheduleSlotRepository.findByScheduleIdAndSlotStartTimeAndSlotEndTime(schedule.getId(), start, end)
                .orElseThrow(() -> new BusinessException(400, "所选排班下暂无该小时间段"));
    }

    private DoctorScheduleSlot resolveSlotByLegacyTimeSlot(Long doctorId, LocalDate date, String timeSlot) {
        LocalTime start = parseTimeSlotStart(timeSlot);
        LocalTime end = parseTimeSlotEnd(timeSlot, start);
        DoctorSchedule schedule = doctorScheduleRepository
                .findByDoctorIdAndScheduleDateAndShiftType(doctorId, date, start.isBefore(LocalTime.NOON) ? "AM" : "PM")
                .or(() -> doctorScheduleRepository.findByDoctorIdAndScheduleDateAndTimeSlot(doctorId, date, timeSlot))
                .orElseThrow(() -> new BusinessException(400, "该医生当前日期暂无排班"));
        return doctorScheduleSlotRepository.findByScheduleIdAndSlotStartTimeAndSlotEndTime(schedule.getId(), start, end)
                .orElseThrow(() -> new BusinessException(400, "该医生当前时间段暂无号源"));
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
        return LocalDateTime.of(date, parseTimeSlotStart(timeSlot));
    }

    private LocalTime parseTimeSlotStart(String timeSlot) {
        String value = normalizeTimeSlot(timeSlot);
        if ("上午".equals(value)) {
            return LocalTime.of(8, 0);
        }
        if ("下午".equals(value)) {
            return LocalTime.of(14, 0);
        }
        String start = value.contains("-") ? value.split("-", 2)[0].trim()
                : value.contains("~") ? value.split("~", 2)[0].trim()
                : value;
        try {
            return LocalTime.parse(start);
        } catch (Exception exception) {
            throw new BusinessException("就诊时间格式错误");
        }
    }

    private LocalTime parseTimeSlotEnd(String timeSlot, LocalTime start) {
        String value = normalizeTimeSlot(timeSlot);
        if ("上午".equals(value)) {
            return LocalTime.of(12, 0);
        }
        if ("下午".equals(value)) {
            return LocalTime.of(17, 0);
        }
        try {
            if (value.contains("-")) {
                return LocalTime.parse(value.split("-", 2)[1].trim());
            }
            if (value.contains("~")) {
                return LocalTime.parse(value.split("~", 2)[1].trim());
            }
            return start.plusMinutes(30);
        } catch (Exception exception) {
            throw new BusinessException("就诊时间格式错误");
        }
    }

    private String normalizeTimeSlot(String timeSlot) {
        if (timeSlot == null || timeSlot.isBlank()) {
            throw new BusinessException("就诊时间不能为空");
        }
        return timeSlot.trim();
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

    /** The patient's own words: what they typed when booking, otherwise what they told the triage assistant. */
    static String symptomFor(String typed, TriageContracts.Handoff triage) {
        if (typed != null && !typed.isBlank()) return typed.strip();
        if (triage == null || triage.symptomDescription() == null || triage.symptomDescription().isBlank()) return typed;
        String s = triage.symptomDescription().strip();
        return s.length() > 1000 ? s.substring(0, 1000) : s;
    }
}
