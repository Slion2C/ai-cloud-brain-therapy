package com.cloudbrain.registration.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.registration.dto.DoctorPatientDetailResponse;
import com.cloudbrain.registration.dto.DoctorPatientQueueResponse;
import com.cloudbrain.registration.dto.DoctorRegistrationCompleteRequest;
import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.cloudbrain.registration.dto.QueueEstimateResponse;
import com.cloudbrain.registration.dto.RegistrationCancelRequest;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.dto.RegistrationRescheduleRequest;
import com.cloudbrain.registration.service.DoctorPatientQueueService;
import com.cloudbrain.registration.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/registration")
public class RegistrationController {

    private final RegistrationService registrationService;
    private final CurrentPatientService currentPatientService;
    private final CurrentDoctorService currentDoctorService;
    private final DoctorPatientQueueService doctorPatientQueueService;

    public RegistrationController(RegistrationService registrationService,
                                  CurrentPatientService currentPatientService,
                                  CurrentDoctorService currentDoctorService,
                                  DoctorPatientQueueService doctorPatientQueueService) {
        this.registrationService = registrationService;
        this.currentPatientService = currentPatientService;
        this.currentDoctorService = currentDoctorService;
        this.doctorPatientQueueService = doctorPatientQueueService;
    }

    @GetMapping("/queue-estimate")
    public Result<QueueEstimateResponse> queueEstimate(@RequestParam Long doctorId,
                                                       @RequestParam String visitDate,
                                                       @RequestParam String timeSlot) {
        return Result.success(registrationService.estimate(doctorId, visitDate, timeSlot));
    }

    @GetMapping("/schedules")
    public Result<List<AvailableScheduleResponse>> schedules(@RequestParam Long departmentId,
                                                             @RequestParam String visitDate) {
        return Result.success(registrationService.availableSchedules(departmentId, visitDate));
    }

    @GetMapping("/doctor/list")
    public Result<List<DoctorPatientQueueResponse>> doctorList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorPatientQueueService.todayList(account));
    }

    /**
     * Completed visits retained for the doctor's medical-history page. The
     * service enforces the outpatient-doctor role and a maximum seven-day
     * window; today's queue endpoint above intentionally remains unchanged.
     */
    @GetMapping("/doctor/history")
    public Result<List<DoctorPatientQueueResponse>> doctorHistory(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false, defaultValue = "7") Integer days) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorPatientQueueService.recentHistory(account, days));
    }

    @GetMapping("/doctor/detail/{registrationId}")
    public Result<DoctorPatientDetailResponse> doctorDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long registrationId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorPatientQueueService.detail(account, registrationId));
    }

    @PostMapping("/doctor/complete")
    public Result<DoctorPatientDetailResponse> doctorComplete(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody DoctorRegistrationCompleteRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorPatientQueueService.completeVisit(account, request));
    }

    @PostMapping("/create")
    public Result<RegistrationResponse> create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @Valid @RequestBody RegistrationCreateRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.create(patient, request));
    }

    @GetMapping("/detail/{registrationId}")
    public Result<RegistrationResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @PathVariable Long registrationId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.detail(patient, registrationId));
    }

    @GetMapping("/{registrationId}/queue")
    public Result<RegistrationResponse> queue(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long registrationId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.detail(patient, registrationId));
    }

    @PostMapping("/{registrationId}/check-in")
    public Result<RegistrationResponse> checkIn(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long registrationId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.checkIn(patient, registrationId));
    }

    @org.springframework.web.bind.annotation.PutMapping("/{registrationId}/reschedule")
    public Result<RegistrationResponse> reschedule(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long registrationId,
            @Valid @RequestBody RegistrationRescheduleRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.reschedule(patient, registrationId, request));
    }

    @GetMapping("/list")
    public Result<List<RegistrationResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.list(patient));
    }

    @PostMapping("/cancel")
    public Result<RegistrationResponse> cancel(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @Valid @RequestBody RegistrationCancelRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(registrationService.cancel(patient, request.registrationId()));
    }
}
