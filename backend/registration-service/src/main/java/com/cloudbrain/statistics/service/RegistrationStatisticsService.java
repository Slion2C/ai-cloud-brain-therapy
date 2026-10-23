package com.cloudbrain.statistics.service;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.common.internal.client.ChartResponse.ChartSeries;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class RegistrationStatisticsService {

    private final RegistrationRepository registrationRepository;
    private final DoctorRepository doctorRepository;

    /**
     * Kept for focused unit tests that only exercise registration aggregation.
     * Spring uses the two-argument constructor below in the running service.
     */
    public RegistrationStatisticsService(RegistrationRepository registrationRepository) {
        this(registrationRepository, null);
    }

    @Autowired
    public RegistrationStatisticsService(RegistrationRepository registrationRepository,
                                         DoctorRepository doctorRepository) {
        this.registrationRepository = registrationRepository;
        this.doctorRepository = doctorRepository;
    }

    public OverviewStatistics overview(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        List<Registration> registrations = filtered(startDate, endDate, departmentId, doctorId);
        long visitCount = registrations.size();
        long completedVisitCount = registrations.stream().filter(this::completed).count();
        return new OverviewStatistics(visitCount, completedVisitCount);
    }

    public VisitTrendStatistics visitTrend(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId,
                                           String granularity) {
        List<Registration> registrations = filtered(startDate, endDate, departmentId, doctorId);
        String normalized = granularity == null || granularity.isBlank()
                ? "DAY"
                : granularity.trim().toUpperCase(Locale.ROOT);
        Map<String, List<Registration>> grouped = registrations.stream()
                .collect(Collectors.groupingBy(registration -> bucket(registration.getVisitDate(), normalized),
                        TreeMap::new, Collectors.toList()));
        List<String> labels = new ArrayList<>(grouped.keySet());
        List<Long> visitData = labels.stream().map(label -> (long) grouped.get(label).size()).toList();
        List<Long> completedData = labels.stream()
                .map(label -> grouped.get(label).stream().filter(this::completed).count())
                .toList();
        return new VisitTrendStatistics("人次", labels,
                List.of(new TrendSeries("挂号量", visitData), new TrendSeries("完成门诊量", completedData)));
    }

    public DepartmentStatistics departments(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        List<DepartmentStatisticsItem> items = filtered(startDate, endDate, departmentId, doctorId).stream()
                .collect(Collectors.groupingBy(registration -> registration.getDepartment().getId(), LinkedHashMap::new,
                        Collectors.toList()))
                .values()
                .stream()
                .map(group -> {
                    Registration first = group.get(0);
                    Department department = first.getDepartment();
                    long completed = group.stream().filter(this::completed).count();
                    return new DepartmentStatisticsItem(department.getId(), department.getName(),
                            group.size(), completed);
                })
                .sorted(Comparator.comparing(DepartmentStatisticsItem::departmentId))
                .toList();
        return new DepartmentStatistics(items);
    }

    public DoctorStatistics doctors(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        Map<Long, Doctor> knownDoctors = doctorRepository == null
                ? Map.of()
                : doctorRepository.findAll().stream()
                .collect(Collectors.toMap(Doctor::getId, doctor -> doctor, (left, right) -> left));
        List<DoctorStatisticsItem> items = filtered(startDate, endDate, departmentId, doctorId).stream()
                .collect(Collectors.groupingBy(registration -> registration.getDoctor() == null
                                ? -1L : registration.getDoctor().getId(), LinkedHashMap::new,
                        Collectors.toList()))
                .values()
                .stream()
                .map(group -> {
                    Registration first = group.get(0);
                    Long groupedDoctorId = first.getDoctor() == null ? null : first.getDoctor().getId();
                    Doctor doctor = groupedDoctorId == null ? null : knownDoctors.get(groupedDoctorId);
                    long completed = group.stream().filter(this::completed).count();
                    double completionRate = group.isEmpty() ? 0 : round4(completed / (double) group.size());
                    String doctorName = doctor == null ? "未关联医生" : doctor.getName();
                    String departmentName = doctor == null || doctor.getDepartment() == null
                            ? "未关联科室" : doctor.getDepartment().getName();
                    return new DoctorStatisticsItem(groupedDoctorId, doctorName,
                            departmentName, group.size(), completed, completionRate);
                })
                .sorted(Comparator.comparingLong(DoctorStatisticsItem::visitCount).reversed())
                .toList();
        return new DoctorStatistics(items);
    }

    public ChartResponse visitTrendChart(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        VisitTrendStatistics statistics = visitTrend(startDate, endDate, departmentId, doctorId, "DAY");
        List<ChartSeries> chartSeries = statistics.labels().isEmpty()
                ? List.of()
                : statistics.series().stream()
                .map(item -> new ChartSeries(item.name(), item.data()))
                .toList();
        return new ChartResponse("门诊量趋势", "LINE", "人次", statistics.labels(), chartSeries);
    }

    public ChartResponse departmentDistributionChart(LocalDate startDate, LocalDate endDate,
                                                     Long departmentId, Long doctorId) {
        DepartmentStatistics statistics = departments(startDate, endDate, departmentId, doctorId);
        List<String> labels = statistics.items().stream()
                .map(DepartmentStatisticsItem::departmentName)
                .toList();
        List<Long> data = statistics.items().stream()
                .map(DepartmentStatisticsItem::visitCount)
                .toList();
        return new ChartResponse("科室分布", "PIE", "人次", labels,
                series("挂号量", data));
    }

    public ChartResponse doctorRankingChart(LocalDate startDate, LocalDate endDate,
                                            Long departmentId, Long doctorId, Integer limit) {
        int size = limit == null || limit <= 0 ? 10 : limit;
        List<DoctorStatisticsItem> items = doctors(startDate, endDate, departmentId, doctorId).items().stream()
                .limit(size)
                .toList();
        List<String> labels = items.stream()
                .map(DoctorStatisticsItem::doctorName)
                .toList();
        List<Long> data = items.stream()
                .map(DoctorStatisticsItem::visitCount)
                .toList();
        return new ChartResponse("医生接诊排行", "BAR", "人次", labels,
                series("接诊量", data));
    }

    private List<Registration> filtered(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        LocalDate start = startDate == null ? LocalDate.now().minusDays(30) : startDate;
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        return registrationRepository.findAll().stream()
                .filter(registration -> registration.getVisitDate() != null && !registration.getVisitDate().isBefore(start))
                .filter(registration -> !registration.getVisitDate().isAfter(end))
                .filter(registration -> departmentId == null || registration.getDepartment().getId().equals(departmentId))
                .filter(registration -> doctorId == null
                        || registration.getDoctor() != null && registration.getDoctor().getId().equals(doctorId))
                .toList();
    }

    private boolean completed(Registration registration) {
        return "COMPLETED".equals(registration.getStatus());
    }

    private String bucket(LocalDate date, String granularity) {
        return switch (granularity) {
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
            case "MONTH" -> date.withDayOfMonth(1).toString().substring(0, 7);
            default -> date.toString();
        };
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    public record OverviewStatistics(long visitCount, long completedVisitCount) {
    }

    public record VisitTrendStatistics(String unit, List<String> labels, List<TrendSeries> series) {
    }

    public record TrendSeries(String name, List<Long> data) {
    }

    private List<ChartSeries> series(String name, List<Long> data) {
        if (data.isEmpty()) {
            return List.of();
        }
        return List.of(new ChartSeries(name, data));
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
