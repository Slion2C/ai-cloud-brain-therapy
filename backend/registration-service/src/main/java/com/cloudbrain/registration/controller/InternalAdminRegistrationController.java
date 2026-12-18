package com.cloudbrain.registration.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DepartmentSaveRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.DepartmentStatusRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleDeleteRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleGenerateRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleSaveRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleSlotSaveRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleStatusRequest;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.domain.DoctorScheduleSlot;
import com.cloudbrain.registration.dto.InternalRegistrationSummary;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.registration.service.ScheduleAvailabilityCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/internal/admin")
public class InternalAdminRegistrationController {

    private static final Logger log = LoggerFactory.getLogger(InternalAdminRegistrationController.class);
    private static final int SLOT_MINUTES = 30;

    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final DoctorScheduleSlotRepository doctorScheduleSlotRepository;
    private final RegistrationRepository registrationRepository;
    private final ScheduleAvailabilityCache scheduleCache;

    public InternalAdminRegistrationController(DepartmentRepository departmentRepository,
                                               DoctorRepository doctorRepository,
                                               DoctorScheduleRepository doctorScheduleRepository,
                                               DoctorScheduleSlotRepository doctorScheduleSlotRepository,
                                               RegistrationRepository registrationRepository,
                                               ScheduleAvailabilityCache scheduleCache) {
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
        this.doctorScheduleRepository = doctorScheduleRepository;
        this.doctorScheduleSlotRepository = doctorScheduleSlotRepository;
        this.registrationRepository = registrationRepository;
        this.scheduleCache = scheduleCache;
    }

    @GetMapping("/departments")
    public Result<List<DepartmentSummaryResponse>> departments() {
        return Result.success(departmentRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(DepartmentSummaryResponse::from)
                .toList());
    }

    @PostMapping("/departments/save")
    public Result<DepartmentSummaryResponse> saveDepartment(@RequestBody DepartmentSaveRequest request) {
        String name = normalizeRequired(request.name(), "科室名称不能为空");
        String description = normalizeOptional(request.description());
        Department department;
        if (request.departmentId() == null) {
            if (departmentRepository.existsByName(name)) {
                throw new BusinessException(400, "科室名称已存在");
            }
            department = new Department(name, description);
        } else {
            department = departmentRepository.findById(request.departmentId())
                    .orElseThrow(() -> new BusinessException(404, "科室不存在"));
            departmentRepository.findByName(name)
                    .filter(existing -> !existing.getId().equals(request.departmentId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "科室名称已存在");
                    });
            department.update(name, description);
        }
        return Result.success(DepartmentSummaryResponse.from(departmentRepository.save(department)));
    }

    @PostMapping("/departments/status")
    public Result<DepartmentSummaryResponse> updateDepartmentStatus(@RequestBody DepartmentStatusRequest request) {
        if (request.departmentId() == null) {
            throw new BusinessException(400, "科室 ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        department.setEnabled(request.enabled());
        return Result.success(DepartmentSummaryResponse.from(departmentRepository.save(department)));
    }

    @GetMapping("/doctors")
    @Transactional(readOnly = true)
    public Result<List<DoctorSummaryResponse>> doctors() {
        return Result.success(doctorRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(DoctorSummaryResponse::from)
                .toList());
    }

    @GetMapping("/schedules")
    @Transactional(readOnly = true)
    public Result<List<ScheduleSummaryResponse>> schedules(@RequestParam(required = false) Long doctorId,
                                                           @RequestParam(required = false) LocalDate dateFrom,
                                                           @RequestParam(required = false) LocalDate dateTo) {
        return Result.success(doctorScheduleRepository.findAll(Sort.by(
                        Sort.Order.asc("scheduleDate"), Sort.Order.asc("startTime"), Sort.Order.asc("id"))).stream()
                .filter(schedule -> doctorId == null || schedule.getDoctor().getId().equals(doctorId))
                .filter(schedule -> dateFrom == null || !schedule.getScheduleDate().isBefore(dateFrom))
                .filter(schedule -> dateTo == null || !schedule.getScheduleDate().isAfter(dateTo))
                .map(this::toScheduleSummary)
                .toList());
    }

    @Transactional
    @PostMapping("/schedules/save")
    public Result<ScheduleSummaryResponse> saveSchedule(@RequestBody ScheduleSaveRequest request) {
        Doctor doctor = doctorRepository.findById(requiredId(request.doctorId(), "doctorId is required"))
                .orElseThrow(() -> new BusinessException(404, "doctor not found"));
        LocalDate scheduleDate = requiredDate(request.scheduleDate(), "scheduleDate is required");
        String timeSlot = normalizeTimeSlot(request.timeSlot(), request.shiftType());
        LocalTime startTime = request.startTime() == null ? parseStartTime(timeSlot) : request.startTime();
        LocalTime endTime = request.endTime() == null ? parseEndTime(timeSlot, startTime) : request.endTime();
        String shiftType = normalizeShiftType(request.shiftType(), startTime);
        int totalQuota = positive(firstNonNull(request.maxVisitCount(), request.totalQuota()), "maxVisitCount must be greater than 0");
        int leftQuota = boundedQuota(firstNonNull(request.leftVisitCount(), request.leftQuota()), totalQuota);

        DoctorSchedule schedule;
        Long previousDepartmentId = null;
        LocalDate previousDate = null;
        if (request.scheduleId() == null) {
            doctorScheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(doctor.getId(), scheduleDate, shiftType)
                    .ifPresent(existing -> {
                        throw duplicateScheduleException(doctor, scheduleDate, shiftType);
                    });
            schedule = new DoctorSchedule(doctor, scheduleDate, timeSlot, totalQuota, leftQuota);
        } else {
            schedule = doctorScheduleRepository.findById(request.scheduleId())
                    .orElseThrow(() -> new BusinessException(404, "schedule not found"));
            previousDepartmentId = departmentId(schedule.getDoctor());
            previousDate = schedule.getScheduleDate();
            doctorScheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(doctor.getId(), scheduleDate, shiftType)
                    .filter(existing -> !existing.getId().equals(request.scheduleId()))
                    .ifPresent(existing -> {
                        throw duplicateScheduleException(doctor, scheduleDate, shiftType);
                    });
            schedule.setDoctor(doctor);
        }
        schedule.update(scheduleDate, timeSlot, shiftType, startTime, endTime, totalQuota, leftQuota);
        if (request.enabled() != null) {
            schedule.setEnabled(request.enabled());
        }
        DoctorSchedule saved;
        try {
            saved = doctorScheduleRepository.saveAndFlush(schedule);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateScheduleException(doctor, scheduleDate, shiftType);
        }
        regenerateSlots(saved, request.slots());
        evictSchedule(previousDepartmentId, previousDate);
        evictSchedule(departmentId(doctor), saved.getScheduleDate());
        return Result.success(toScheduleSummary(doctorScheduleRepository.findById(saved.getId()).orElse(saved)));
    }

    @Transactional
    @PostMapping("/schedules/status")
    public Result<ScheduleSummaryResponse> updateScheduleStatus(@RequestBody ScheduleStatusRequest request) {
        if (request.scheduleId() == null) {
            throw new BusinessException(400, "scheduleId is required");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "enabled is required");
        }
        DoctorSchedule schedule = doctorScheduleRepository.findById(request.scheduleId())
                .orElseThrow(() -> new BusinessException(404, "schedule not found"));
        schedule.setEnabled(request.enabled());
        doctorScheduleRepository.save(schedule);
        doctorScheduleSlotRepository.findByScheduleIdOrderBySlotStartTimeAsc(schedule.getId())
                .forEach(slot -> {
                    slot.setEnabled(request.enabled());
                    doctorScheduleSlotRepository.save(slot);
                });
        evictSchedule(departmentId(schedule.getDoctor()), schedule.getScheduleDate());
        return Result.success(toScheduleSummary(doctorScheduleRepository.findById(schedule.getId()).orElse(schedule)));
    }

    @Transactional
    @PostMapping("/schedules/delete")
    public Result<Void> deleteSchedule(@RequestBody ScheduleDeleteRequest request) {
        if (request.scheduleId() == null) {
            throw new BusinessException(400, "scheduleId is required");
        }
        DoctorSchedule schedule = doctorScheduleRepository.findById(request.scheduleId())
                .orElseThrow(() -> new BusinessException(404, "schedule not found"));
        Long departmentId = departmentId(schedule.getDoctor());
        LocalDate scheduleDate = schedule.getScheduleDate();
        doctorScheduleSlotRepository.deleteByScheduleId(schedule.getId());
        doctorScheduleRepository.delete(schedule);
        evictSchedule(departmentId, scheduleDate);
        return Result.success(null);
    }

    @Transactional
    @PostMapping("/schedules/ai-generate")
    public Result<List<ScheduleSummaryResponse>> generateSchedules(@RequestBody ScheduleGenerateRequest request) {
        Doctor doctor = doctorRepository.findById(requiredId(request.doctorId(), "doctorId is required"))
                .orElseThrow(() -> new BusinessException(404, "doctor not found"));
        LocalDate startDate = request.startDate() == null ? LocalDate.now().plusDays(1) : request.startDate();
        int days = request.days() == null ? 7 : request.days();
        if (days <= 0 || days > 31) {
            throw new BusinessException(400, "days must be between 1 and 31");
        }
        int totalQuota = request.totalQuota() == null ? 30 : positive(request.totalQuota(), "totalQuota must be greater than 0");
        List<String> slots = request.timeSlots() == null || request.timeSlots().isEmpty()
                ? List.of("08:00-12:00", "14:00-17:00")
                : request.timeSlots().stream().map(InternalAdminRegistrationController::normalizeOptional)
                .filter(slot -> slot != null && !slot.isBlank()).toList();
        if (slots.isEmpty()) {
            throw new BusinessException(400, "timeSlots cannot be empty");
        }
        for (int i = 0; i < days; i++) {
            LocalDate date = startDate.plusDays(i);
            for (String slotText : slots) {
                LocalTime start = parseStartTime(slotText);
                String shiftType = normalizeShiftType(null, start);
                DoctorSchedule schedule = doctorScheduleRepository
                        .findByDoctorIdAndScheduleDateAndShiftType(doctor.getId(), date, shiftType)
                        .orElseGet(() -> doctorScheduleRepository.save(
                                new DoctorSchedule(doctor, date, slotText, totalQuota, totalQuota)));
                if (doctorScheduleSlotRepository.findByScheduleIdOrderBySlotStartTimeAsc(schedule.getId()).isEmpty()) {
                    regenerateSlots(schedule, null);
                }
            }
        }
        Long departmentId = departmentId(doctor);
        for (int day = 0; day < days; day++) {
            evictSchedule(departmentId, startDate.plusDays(day));
        }
        return Result.success(doctorScheduleRepository.findByDoctorIdOrderByScheduleDateAscTimeSlotAsc(doctor.getId()).stream()
                .filter(schedule -> !schedule.getScheduleDate().isBefore(startDate))
                .filter(schedule -> !schedule.getScheduleDate().isAfter(startDate.plusDays(days - 1L)))
                .map(this::toScheduleSummary)
                .toList());
    }

    @GetMapping("/registrations")
    @Transactional(readOnly = true)
    public Result<List<InternalRegistrationSummary>> registrations(
            @RequestParam(required = false) LocalDate dateFrom,
            @RequestParam(required = false) LocalDate dateTo,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        LocalDate from = dateFrom == null ? LocalDate.now().minusDays(30) : dateFrom;
        LocalDate to = dateTo == null ? LocalDate.now() : dateTo;
        String query = keyword == null ? "" : keyword.trim().toLowerCase();
        List<InternalRegistrationSummary> result = registrationRepository
                .findByVisitDateBetweenOrderByVisitDateAscQueueNoAsc(from, to).stream()
                .filter(item -> departmentId == null || departmentId.equals(item.getDepartment().getId()))
                .filter(item -> doctorId == null || doctorId.equals(item.getDoctor().getId()))
                .filter(item -> status == null || status.isBlank() || status.equalsIgnoreCase(item.getStatus()))
                .filter(item -> query.isBlank()
                        || contains(item.getPatient().getName(), query)
                        || contains(item.getRegistrationNo(), query)
                        || contains(item.getQueueNo(), query))
                .map(InternalRegistrationSummary::from)
                .toList();
        return Result.success(result);
    }

    @PostMapping("/registrations/{registrationId}/action")
    @Transactional
    public Result<InternalRegistrationSummary> registrationAction(
            @PathVariable Long registrationId, @RequestBody RegistrationAction request) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        String action = request == null || request.action() == null ? "" : request.action().trim().toUpperCase();
        switch (action) {
            case "CALL" -> registration.startVisit();
            case "CHECK_IN" -> registration.checkIn();
            case "SKIP" -> registration.skip();
            case "CANCEL" -> registration.cancel();
            case "NO_SHOW" -> registration.markNoShow();
            default -> throw new BusinessException(400, "不支持的挂号操作");
        }
        return Result.success(InternalRegistrationSummary.from(registrationRepository.save(registration)));
    }

    public record RegistrationAction(String action, String reason) {}

    private void evictSchedule(Long departmentId, LocalDate scheduleDate) {
        if (scheduleCache == null || departmentId == null || scheduleDate == null) {
            return;
        }
        try {
            scheduleCache.evictAfterCommit(departmentId, scheduleDate);
        } catch (RuntimeException ex) {
            log.warn("schedule cache evict failed departmentId={} date={} cause={}",
                    departmentId, scheduleDate, ex.getClass().getSimpleName());
        }
    }

    private static Long departmentId(Doctor doctor) {
        if (doctor == null || doctor.getDepartment() == null) {
            return null;
        }
        return doctor.getDepartment().getId();
    }

    private static boolean contains(String value, String query) {
        return value != null && value.toLowerCase().contains(query);
    }

    private void regenerateSlots(DoctorSchedule schedule, List<ScheduleSlotSaveRequest> customSlots) {
        doctorScheduleSlotRepository.deleteByScheduleId(schedule.getId());
        List<ScheduleSlotSaveRequest> source = customSlots == null || customSlots.isEmpty()
                ? defaultSlotRequests(schedule)
                : customSlots;
        int sum = source.stream()
                .map(ScheduleSlotSaveRequest::maxVisitCount)
                .filter(value -> value != null)
                .mapToInt(Integer::intValue)
                .sum();
        if (sum > schedule.getMaxVisitCount()) {
            throw new BusinessException(400, "slot maxVisitCount sum cannot exceed schedule maxVisitCount");
        }
        for (ScheduleSlotSaveRequest request : source) {
            LocalTime start = requiredTime(request.slotStartTime(), "slotStartTime is required");
            LocalTime end = requiredTime(request.slotEndTime(), "slotEndTime is required");
            int max = nonNegative(request.maxVisitCount(), "slot maxVisitCount must be greater than or equal to 0");
            int left = boundedQuota(request.leftVisitCount(), max);
            DoctorScheduleSlot slot = new DoctorScheduleSlot(schedule, schedule.getDoctor(), start, end, max, left);
            if (request.enabled() != null) {
                slot.setEnabled(request.enabled());
            } else if (max == 0) {
                slot.setEnabled(false);
            }
            doctorScheduleSlotRepository.save(slot);
        }
    }

    private List<ScheduleSlotSaveRequest> defaultSlotRequests(DoctorSchedule schedule) {
        long duration = Duration.between(schedule.getStartTime(), schedule.getEndTime()).toMinutes();
        int slotCount = Math.max(1, (int) Math.ceil(duration / (double) SLOT_MINUTES));
        int baseMax = schedule.getMaxVisitCount() / slotCount;
        int maxRemainder = schedule.getMaxVisitCount() % slotCount;
        int baseLeft = schedule.getLeftVisitCount() / slotCount;
        int leftRemainder = schedule.getLeftVisitCount() % slotCount;
        List<ScheduleSlotSaveRequest> result = new ArrayList<>();
        for (int i = 0; i < slotCount; i++) {
            LocalTime start = schedule.getStartTime().plusMinutes((long) i * SLOT_MINUTES);
            LocalTime end = start.plusMinutes(SLOT_MINUTES);
            if (end.isAfter(schedule.getEndTime())) {
                end = schedule.getEndTime();
            }
            int max = baseMax + (i < maxRemainder ? 1 : 0);
            int left = Math.min(max, baseLeft + (i < leftRemainder ? 1 : 0));
            result.add(new ScheduleSlotSaveRequest(null, start, end, max, left, max > 0));
        }
        return result;
    }

    private ScheduleSummaryResponse toScheduleSummary(DoctorSchedule schedule) {
        return ScheduleSummaryResponse.from(schedule,
                doctorScheduleSlotRepository.findByScheduleIdOrderBySlotStartTimeAsc(schedule.getId()));
    }

    public record DepartmentSummaryResponse(Long departmentId, String name, String description, Boolean enabled) {
        static DepartmentSummaryResponse from(Department department) {
            return new DepartmentSummaryResponse(department.getId(), department.getName(),
                    department.getDescription(), department.getEnabled());
        }
    }

    public record DoctorSummaryResponse(Long doctorId, Long departmentId, String departmentName, String name,
                                        String title, String specialty, Boolean enabled) {
        static DoctorSummaryResponse from(Doctor doctor) {
            return new DoctorSummaryResponse(
                    doctor.getId(),
                    doctor.getDepartment() == null ? null : doctor.getDepartment().getId(),
                    doctor.getDepartment() == null ? null : doctor.getDepartment().getName(),
                    doctor.getName(),
                    doctor.getTitle(),
                    doctor.getSpecialty(),
                    doctor.getEnabled()
            );
        }
    }

    public record ScheduleSummaryResponse(Long scheduleId, Long doctorId, String doctorName, String departmentName,
                                          LocalDate scheduleDate, String timeSlot, String shiftType,
                                          LocalTime startTime, LocalTime endTime, Integer totalQuota,
                                          Integer leftQuota, Integer maxVisitCount, Integer leftVisitCount,
                                          String status, Boolean enabled, List<ScheduleSlotSummaryResponse> slots) {
        static ScheduleSummaryResponse from(DoctorSchedule schedule, List<DoctorScheduleSlot> slots) {
            return new ScheduleSummaryResponse(
                    schedule.getId(),
                    schedule.getDoctor().getId(),
                    schedule.getDoctor().getName(),
                    schedule.getDoctor().getDepartment() == null ? null : schedule.getDoctor().getDepartment().getName(),
                    schedule.getScheduleDate(),
                    schedule.getTimeSlot(),
                    schedule.getShiftType(),
                    schedule.getStartTime(),
                    schedule.getEndTime(),
                    schedule.getTotalQuota(),
                    schedule.getLeftQuota(),
                    schedule.getMaxVisitCount(),
                    schedule.getLeftVisitCount(),
                    schedule.getStatus(),
                    schedule.getEnabled(),
                    slots.stream().map(ScheduleSlotSummaryResponse::from).toList()
            );
        }
    }

    public record ScheduleSlotSummaryResponse(Long slotId, String timeSlot, LocalTime slotStartTime,
                                              LocalTime slotEndTime, Integer maxVisitCount,
                                              Integer leftVisitCount, Boolean enabled) {
        static ScheduleSlotSummaryResponse from(DoctorScheduleSlot slot) {
            return new ScheduleSlotSummaryResponse(
                    slot.getId(),
                    slot.getSlotStartTime() + "-" + slot.getSlotEndTime(),
                    slot.getSlotStartTime(),
                    slot.getSlotEndTime(),
                    slot.getMaxVisitCount(),
                    slot.getLeftVisitCount(),
                    slot.getEnabled()
            );
        }
    }

    private static String normalizeTimeSlot(String timeSlot, String shiftType) {
        String normalized = normalizeOptional(timeSlot);
        if (normalized != null && !normalized.isBlank()) {
            return normalized;
        }
        return "PM".equalsIgnoreCase(shiftType) ? "14:00-17:00" : "08:00-12:00";
    }

    private static LocalTime parseStartTime(String timeSlot) {
        String value = normalizeRequired(timeSlot, "timeSlot is required");
        if ("上午".equals(value)) return LocalTime.of(8, 0);
        if ("下午".equals(value)) return LocalTime.of(14, 0);
        return LocalTime.parse(value.contains("-") ? value.split("-", 2)[0].trim()
                : value.contains("~") ? value.split("~", 2)[0].trim()
                : value);
    }

    private static LocalTime parseEndTime(String timeSlot, LocalTime startTime) {
        String value = normalizeRequired(timeSlot, "timeSlot is required");
        if ("上午".equals(value)) return LocalTime.of(12, 0);
        if ("下午".equals(value)) return LocalTime.of(17, 0);
        if (value.contains("-")) return LocalTime.parse(value.split("-", 2)[1].trim());
        if (value.contains("~")) return LocalTime.parse(value.split("~", 2)[1].trim());
        return startTime.plusMinutes(SLOT_MINUTES);
    }

    private static String normalizeShiftType(String shiftType, LocalTime startTime) {
        String normalized = shiftType == null || shiftType.isBlank()
                ? (startTime.isBefore(LocalTime.NOON) ? "AM" : "PM")
                : shiftType.trim().toUpperCase();
        if (!"AM".equals(normalized) && !"PM".equals(normalized)) {
            throw new BusinessException(400, "shiftType must be AM or PM");
        }
        return normalized;
    }

    private static BusinessException duplicateScheduleException(Doctor doctor, LocalDate scheduleDate, String shiftType) {
        String doctorName = doctor == null ? "该医生" : doctor.getName();
        String shiftName = "PM".equalsIgnoreCase(shiftType) ? "下午" : "上午";
        return new BusinessException(400, doctorName + "在" + scheduleDate + shiftName + "已有排班，请勿重复添加");
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        return value == null ? null : value.trim();
    }

    private static Long requiredId(Long value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static LocalDate requiredDate(LocalDate value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static LocalTime requiredTime(LocalTime value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static int positive(Integer value, String message) {
        if (value == null || value <= 0) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static int nonNegative(Integer value, String message) {
        if (value == null || value < 0) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private static int boundedQuota(Integer value, int totalQuota) {
        int normalized = value == null ? totalQuota : value;
        if (normalized < 0 || normalized > totalQuota) {
            throw new BusinessException(400, "leftQuota must be between 0 and totalQuota");
        }
        return normalized;
    }

    private static Integer firstNonNull(Integer first, Integer second) {
        return first == null ? second : first;
    }
}
