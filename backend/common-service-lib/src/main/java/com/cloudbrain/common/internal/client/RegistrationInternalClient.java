package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public class RegistrationInternalClient extends AbstractInternalClient {

    public RegistrationInternalClient(InternalRestClientFactory restClientFactory,
                                      InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("registration-service"));
    }

    public RegistrationSummary registration(Long registrationId) {
        return get("/internal/registration/" + registrationId,
                new ParameterizedTypeReference<Result<RegistrationSummary>>() {});
    }

    public List<RegistrationSummary> patientRegistrations(Long patientId) {
        return get("/internal/registration/patients/" + patientId + "/registrations",
                new ParameterizedTypeReference<Result<List<RegistrationSummary>>>() {});
    }

    public DoctorRegistrationAccess doctorAccess(Long registrationId, Long doctorAccountId) {
        return get("/internal/registration/" + registrationId + "/doctor-access?doctorAccountId=" + doctorAccountId,
                new ParameterizedTypeReference<Result<DoctorRegistrationAccess>>() {});
    }

    public DoctorRegistrationAccess doctorPatientAccess(Long patientId, Long doctorAccountId) {
        return get("/internal/registration/patients/" + patientId + "/doctor-access?doctorAccountId=" + doctorAccountId,
                new ParameterizedTypeReference<Result<DoctorRegistrationAccess>>() {});
    }

    public RegistrationSummary startVisit(Long registrationId, Long doctorAccountId) {
        return post("/internal/registration/" + registrationId + "/start-visit?doctorAccountId=" + doctorAccountId,
                null,
                new ParameterizedTypeReference<Result<RegistrationSummary>>() {});
    }

    public List<DepartmentSummary> departments() {
        return get("/internal/registration/departments",
                new ParameterizedTypeReference<Result<List<DepartmentSummary>>>() {});
    }

    public List<DoctorSummary> doctorsByDepartment(Long departmentId) {
        return get("/internal/registration/departments/" + departmentId + "/doctors",
                new ParameterizedTypeReference<Result<List<DoctorSummary>>>() {});
    }

    public DoctorQueueEstimate queueEstimate(Long doctorId) {
        return get("/internal/registration/doctors/" + doctorId + "/queue-estimate",
                new ParameterizedTypeReference<Result<DoctorQueueEstimate>>() {});
    }

    public DepartmentSummary departmentByName(String departmentName) {
        return get("/internal/registration/departments/by-name?name=" + encode(departmentName),
                new ParameterizedTypeReference<Result<DepartmentSummary>>() {});
    }

    public List<DepartmentSummary> adminDepartments() {
        return get("/internal/admin/departments",
                new ParameterizedTypeReference<Result<List<DepartmentSummary>>>() {});
    }

    public DepartmentSummary adminSaveDepartment(DepartmentSaveRequest request) {
        return post("/internal/admin/departments/save", request,
                new ParameterizedTypeReference<Result<DepartmentSummary>>() {});
    }

    public DepartmentSummary adminUpdateDepartmentStatus(DepartmentStatusRequest request) {
        return post("/internal/admin/departments/status", request,
                new ParameterizedTypeReference<Result<DepartmentSummary>>() {});
    }

    public List<DoctorSummary> adminDoctors() {
        return get("/internal/admin/doctors",
                new ParameterizedTypeReference<Result<List<DoctorSummary>>>() {});
    }

    public List<InternalRegistrationSummary> adminRegistrations(LocalDate dateFrom, LocalDate dateTo,
                                                                Long departmentId, Long doctorId,
                                                                String status, String keyword) {
        StringBuilder uri = new StringBuilder("/internal/admin/registrations?");
        if (dateFrom != null) uri.append("dateFrom=").append(dateFrom).append('&');
        if (dateTo != null) uri.append("dateTo=").append(dateTo).append('&');
        if (departmentId != null) uri.append("departmentId=").append(departmentId).append('&');
        if (doctorId != null) uri.append("doctorId=").append(doctorId).append('&');
        if (status != null) uri.append("status=").append(encode(status)).append('&');
        if (keyword != null) uri.append("keyword=").append(encode(keyword)).append('&');
        return get(uri.toString(), new ParameterizedTypeReference<Result<List<InternalRegistrationSummary>>>() {});
    }

    public InternalRegistrationSummary adminRegistrationAction(Long registrationId, String action, String reason) {
        return post("/internal/admin/registrations/" + registrationId + "/action",
                new AdminRegistrationAction(action, reason),
                new ParameterizedTypeReference<Result<InternalRegistrationSummary>>() {});
    }

    public List<ScheduleSummary> adminSchedules(Long doctorId, LocalDate dateFrom, LocalDate dateTo) {
        StringBuilder uri = new StringBuilder("/internal/admin/schedules?");
        if (doctorId != null) {
            uri.append("doctorId=").append(doctorId).append("&");
        }
        if (dateFrom != null) {
            uri.append("dateFrom=").append(dateFrom).append("&");
        }
        if (dateTo != null) {
            uri.append("dateTo=").append(dateTo).append("&");
        }
        return get(uri.toString(), new ParameterizedTypeReference<Result<List<ScheduleSummary>>>() {});
    }

    public ScheduleSummary adminSaveSchedule(ScheduleSaveRequest request) {
        return post("/internal/admin/schedules/save", request,
                new ParameterizedTypeReference<Result<ScheduleSummary>>() {});
    }

    public ScheduleSummary adminUpdateScheduleStatus(ScheduleStatusRequest request) {
        return post("/internal/admin/schedules/status", request,
                new ParameterizedTypeReference<Result<ScheduleSummary>>() {});
    }

    public void adminDeleteSchedule(ScheduleDeleteRequest request) {
        post("/internal/admin/schedules/delete", request,
                new ParameterizedTypeReference<Result<Void>>() {});
    }

    public List<ScheduleSummary> adminGenerateSchedules(ScheduleGenerateRequest request) {
        return post("/internal/admin/schedules/ai-generate", request,
                new ParameterizedTypeReference<Result<List<ScheduleSummary>>>() {});
    }

    public RegistrationOverviewStatistics adminStatisticsOverview(LocalDate startDate, LocalDate endDate,
                                                                  Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/overview", startDate, endDate, departmentId, doctorId, null),
                new ParameterizedTypeReference<Result<RegistrationOverviewStatistics>>() {});
    }

    public VisitTrendStatistics adminVisitTrend(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                Long doctorId, String granularity) {
        return get(statisticsUri("/internal/admin/statistics/visits/trend", startDate, endDate, departmentId,
                        doctorId, granularity),
                new ParameterizedTypeReference<Result<VisitTrendStatistics>>() {});
    }

    public DepartmentStatistics adminDepartmentStatistics(LocalDate startDate, LocalDate endDate,
                                                          Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/departments", startDate, endDate, departmentId, doctorId, null),
                new ParameterizedTypeReference<Result<DepartmentStatistics>>() {});
    }

    public DoctorStatistics adminDoctorStatistics(LocalDate startDate, LocalDate endDate,
                                                  Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/doctors", startDate, endDate, departmentId, doctorId, null),
                new ParameterizedTypeReference<Result<DoctorStatistics>>() {});
    }

    public ChartResponse adminVisitTrendChart(LocalDate startDate, LocalDate endDate, Long departmentId,
                                              Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/charts/visit-trend", startDate, endDate,
                        departmentId, doctorId, null),
                new ParameterizedTypeReference<Result<ChartResponse>>() {});
    }

    public ChartResponse adminDepartmentDistributionChart(LocalDate startDate, LocalDate endDate,
                                                          Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/charts/department-distribution", startDate, endDate,
                        departmentId, doctorId, null),
                new ParameterizedTypeReference<Result<ChartResponse>>() {});
    }

    public ChartResponse adminDoctorRankingChart(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                 Long doctorId, Integer limit) {
        return get(statisticsUri("/internal/admin/statistics/charts/doctor-ranking", startDate, endDate,
                        departmentId, doctorId, null)
                        + "&limit=" + (limit == null ? "" : limit),
                new ParameterizedTypeReference<Result<ChartResponse>>() {});
    }

    private String statisticsUri(String path, LocalDate startDate, LocalDate endDate, Long departmentId,
                                 Long doctorId, String granularity) {
        return path + "?startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + "&doctorId=" + (doctorId == null ? "" : doctorId)
                + (granularity == null ? "" : "&granularity=" + encode(granularity));
    }

    public record RegistrationSummary(Long registrationId, String registrationNo, Long patientId, String patientName,
                                      Long doctorId, String doctorName, Long departmentId, String departmentName,
                                      LocalDate visitDate, String timeSlot, String status, String symptomDescription,
                                      String queueNo, BigDecimal feeAmount, String paymentMethod,
                                      LocalDateTime createdAt, LocalDateTime calledAt, LocalDateTime completedAt) {
    }

    public record DoctorRegistrationAccess(boolean allowed, String reason, Long registrationId, Long patientId,
                                           Long linkedDoctorId, String status) {
    }

    public record DepartmentSummary(Long departmentId, String name, String description, Boolean enabled) {
    }

    public record DoctorSummary(Long doctorId, Long departmentId, String departmentName, String name,
                                String title, String specialty, Boolean enabled) {
    }

    public record DoctorQueueEstimate(Long doctorId, String doctorName, long todayTotal,
                                      long activeCount, long estimatedWaitMinutes) {
    }

    public record DepartmentSaveRequest(Long departmentId, String name, String description) {
    }

    public record DepartmentStatusRequest(Long departmentId, Boolean enabled) {
    }

    public record ScheduleSummary(Long scheduleId, Long doctorId, String doctorName, String departmentName,
                                  LocalDate scheduleDate, String timeSlot, String shiftType,
                                  LocalTime startTime, LocalTime endTime, Integer totalQuota,
                                  Integer leftQuota, Integer maxVisitCount, Integer leftVisitCount,
                                  String status, Boolean enabled, List<ScheduleSlotSummary> slots) {
    }

    public record ScheduleSaveRequest(Long scheduleId, Long doctorId, LocalDate scheduleDate, String timeSlot,
                                      String shiftType, LocalTime startTime, LocalTime endTime,
                                      Integer totalQuota, Integer leftQuota, Integer maxVisitCount,
                                      Integer leftVisitCount, Boolean enabled, List<ScheduleSlotSaveRequest> slots) {
    }

    public record ScheduleSlotSummary(Long slotId, String timeSlot, LocalTime slotStartTime, LocalTime slotEndTime,
                                      Integer maxVisitCount, Integer leftVisitCount, Boolean enabled) {
    }

    public record ScheduleSlotSaveRequest(Long slotId, LocalTime slotStartTime, LocalTime slotEndTime,
                                          Integer maxVisitCount, Integer leftVisitCount, Boolean enabled) {
    }

    public record ScheduleStatusRequest(Long scheduleId, Boolean enabled) {
    }

    public record ScheduleDeleteRequest(Long scheduleId) {
    }

    public record ScheduleGenerateRequest(Long doctorId, LocalDate startDate, Integer days,
                                          List<String> timeSlots, Integer totalQuota) {
    }

    public record RegistrationOverviewStatistics(long visitCount, long completedVisitCount) {
    }

    public record AdminRegistrationAction(String action, String reason) {
    }

    public record InternalRegistrationSummary(Long registrationId, String registrationNo, Long patientId,
                                              String patientName, Long doctorId, String doctorName,
                                              Long departmentId, String departmentName, LocalDate visitDate,
                                              String timeSlot, String status, String symptomDescription,
                                              String queueNo, java.math.BigDecimal feeAmount,
                                              String paymentMethod, LocalDateTime createdAt,
                                              LocalDateTime calledAt, LocalDateTime completedAt) {
    }

    public record VisitTrendStatistics(String unit, List<String> labels, List<TrendSeries> series) {
    }

    public record TrendSeries(String name, List<Long> data) {
    }

    public record DepartmentStatistics(List<DepartmentStatisticsItem> items) {
    }

    public record DepartmentStatisticsItem(Long departmentId, String departmentName, long visitCount,
                                           long completedVisitCount) {
    }

    public record DoctorStatistics(List<DoctorStatisticsItem> items) {
    }

    public record DoctorStatisticsItem(Long doctorId, String doctorName, String departmentName, long visitCount,
                                       long completedVisitCount, double completionRate) {
    }
}
