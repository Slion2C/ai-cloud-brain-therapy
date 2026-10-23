package com.cloudbrain.device.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.device.domain.MedicalDevice;
import com.cloudbrain.device.domain.MedicalDeviceCategory;
import com.cloudbrain.device.domain.MedicalDeviceMaintenance;
import com.cloudbrain.device.domain.MedicalDeviceUsageRecord;
import com.cloudbrain.device.repository.MedicalDeviceCategoryRepository;
import com.cloudbrain.device.repository.MedicalDeviceMaintenanceRepository;
import com.cloudbrain.device.repository.MedicalDeviceRepository;
import com.cloudbrain.device.repository.MedicalDeviceUsageRecordRepository;
import com.cloudbrain.examorder.domain.ExamDeviceRequirement;
import com.cloudbrain.examorder.repository.ExamDeviceRequirementRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import jakarta.persistence.EntityManager;

@Service
public class MedicalDeviceManagementService {

    private static final List<String> DEVICE_STATUSES = List.of("ENABLED", "STOPPED", "USING", "MAINTENANCE", "ABNORMAL");

    private final MedicalDeviceCategoryRepository categoryRepository;
    private final MedicalDeviceRepository deviceRepository;
    private final MedicalDeviceMaintenanceRepository maintenanceRepository;
    private final MedicalDeviceUsageRecordRepository usageRecordRepository;
    private final RegistrationInternalClient registrationInternalClient;
    private final ExamDeviceRequirementRepository examRequirements;
    private final EntityManager entityManager;

    @Autowired
    public MedicalDeviceManagementService(MedicalDeviceCategoryRepository categoryRepository,
                                          MedicalDeviceRepository deviceRepository,
                                          MedicalDeviceMaintenanceRepository maintenanceRepository,
                                          MedicalDeviceUsageRecordRepository usageRecordRepository,
                                          RegistrationInternalClient registrationInternalClient,
                                          ExamDeviceRequirementRepository examRequirements,
                                          EntityManager entityManager) {
        this.categoryRepository = categoryRepository;
        this.deviceRepository = deviceRepository;
        this.maintenanceRepository = maintenanceRepository;
        this.usageRecordRepository = usageRecordRepository;
        this.registrationInternalClient = registrationInternalClient;
        this.examRequirements = examRequirements;
        this.entityManager = entityManager;
    }

    public MedicalDeviceManagementService(MedicalDeviceCategoryRepository categoryRepository,
                                          MedicalDeviceRepository deviceRepository,
                                          MedicalDeviceMaintenanceRepository maintenanceRepository,
                                          MedicalDeviceUsageRecordRepository usageRecordRepository,
                                          RegistrationInternalClient registrationInternalClient) {
        this(categoryRepository, deviceRepository, maintenanceRepository, usageRecordRepository,
                registrationInternalClient, null, null);
    }

    public List<DeviceCategoryResponse> categories(Boolean enabled) {
        List<MedicalDeviceCategory> source = enabled == null
                ? categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                : categoryRepository.findByEnabledOrderByIdAsc(enabled);
        return source.stream().map(this::toCategoryResponse).toList();
    }

    @Transactional
    public DeviceCategorySaveResponse saveCategory(DeviceCategorySaveRequest request) {
        String code = required(request.categoryCode(), "Category code is required").toUpperCase(Locale.ROOT);
        String name = required(request.categoryName(), "Category name is required");
        MedicalDeviceCategory category;
        if (request.categoryId() == null) {
            if (categoryRepository.existsByCategoryCode(code)) {
                throw new BusinessException(400, "Category code already exists");
            }
            categoryRepository.findByCategoryName(name).ifPresent(existing -> {
                throw new BusinessException(400, "Category name already exists");
            });
            category = new MedicalDeviceCategory(code, name, request.enabled(), optional(request.remark()));
        } else {
            category = categoryRepository.findById(request.categoryId())
                    .orElseThrow(() -> new BusinessException(404, "Device category not found"));
            categoryRepository.findByCategoryCode(code)
                    .filter(existing -> !existing.getId().equals(request.categoryId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "Category code already exists");
                    });
            categoryRepository.findByCategoryName(name)
                    .filter(existing -> !existing.getId().equals(request.categoryId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "Category name already exists");
                    });
            category.update(code, name, request.enabled(), optional(request.remark()));
        }
        return DeviceCategorySaveResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public DeviceCategoryStatusResponse updateCategoryStatus(DeviceCategoryStatusRequest request) {
        Long categoryId = requiredId(request.categoryId(), "categoryId is required");
        if (request.enabled() == null) {
            throw new BusinessException(400, "enabled is required");
        }
        MedicalDeviceCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new BusinessException(404, "Device category not found"));
        category.setEnabled(request.enabled());
        return DeviceCategoryStatusResponse.from(categoryRepository.save(category));
    }

    @Transactional(readOnly = true)
    public DevicePageResponse devices(String keyword, Long categoryId, Long departmentId, String status,
                                      Integer page, Integer pageSize) {
        return devices(keyword, categoryId, departmentId, status, null, page, pageSize);
    }

    @Transactional(readOnly = true)
    public DevicePageResponse devices(String keyword, Long categoryId, Long departmentId, String status,
                                      String groupCode, Integer page, Integer pageSize) {
        String normalizedKeyword = optional(keyword);
        String normalizedStatus = optional(status) == null ? null : normalizeStatus(status);
        int currentPage = page == null || page < 1 ? 1 : page;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 200);
        List<DeviceResponse> all = deviceRepository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt")).stream()
                .filter(device -> categoryId == null || device.getCategory().getId().equals(categoryId))
                .filter(device -> departmentId == null || device.getDepartmentId().equals(departmentId))
                .filter(device -> normalizedStatus == null || normalizedStatus.equals(device.getStatus()))
                .filter(device -> groupCode == null || groupCode.equals(device.getGroupCode()))
                .filter(device -> matchesKeyword(device, normalizedKeyword))
                .map(this::toDeviceResponse)
                .toList();
        int total = all.size();
        int from = Math.min((currentPage - 1) * size, total);
        int to = Math.min(from + size, total);
        return new DevicePageResponse(total, all.subList(from, to));
    }

    public DeviceDetailResponse device(Long deviceId) {
        return toDeviceDetail(deviceRepository.findById(requiredId(deviceId, "deviceId is required"))
                .orElseThrow(() -> new BusinessException(404, "Device not found")));
    }

    @Transactional
    public DeviceSaveResponse saveDevice(DeviceSaveRequest request) {
        String code = required(request.deviceCode(), "Device code is required").toUpperCase(Locale.ROOT);
        String name = required(request.deviceName(), "Device name is required");
        MedicalDeviceCategory category = categoryRepository.findById(requiredId(request.categoryId(), "categoryId is required"))
                .orElseThrow(() -> new BusinessException(404, "Device category not found"));
        if (!Boolean.TRUE.equals(category.getEnabled())) {
            throw new BusinessException(400, "Device category is disabled");
        }
        Long departmentId = requiredId(request.departmentId(), "departmentId is required");
        RegistrationInternalClient.DepartmentSummary department = registrationInternalClient.adminDepartments().stream()
                .filter(item -> item.departmentId().equals(departmentId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(404, "Department not found"));
        String status = normalizeStatus(request.status() == null ? "ENABLED" : request.status());
        String groupCode = required(request.groupCode(), "groupCode is required").toUpperCase(Locale.ROOT);
        java.util.List<?> groups = entityManager.createNativeQuery(
                        "select group_name, resource_kind from diagnostic_device_group where group_code=?1 and enabled=true")
                .setParameter(1, groupCode).getResultList();
        if (groups.isEmpty()) {
            throw new BusinessException(400, "能力分组不存在或已停用");
        }
        Object[] group = (Object[]) groups.get(0);
        String groupName = String.valueOf(group[0]);

        MedicalDevice device;
        if (request.deviceId() == null) {
            deviceRepository.findByDeviceCode(code).ifPresent(existing -> {
                throw new BusinessException(400, "Device code already exists");
            });
            device = new MedicalDevice(code, name, category, department.departmentId(), department.name(),
                    optional(request.manufacturer()), optional(request.model()), optional(request.location()),
                    status, request.purchaseDate(), optional(request.remark()));
        } else {
            device = deviceRepository.findById(request.deviceId())
                    .orElseThrow(() -> new BusinessException(404, "Device not found"));
            deviceRepository.findByDeviceCode(code)
                    .filter(existing -> !existing.getId().equals(request.deviceId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "Device code already exists");
                    });
            device.update(code, name, category, department.departmentId(), department.name(),
                    optional(request.manufacturer()), optional(request.model()), optional(request.location()),
                    status, request.purchaseDate(), optional(request.remark()));
        }
        device.setCapabilityGroup(groupCode, groupName);
        return DeviceSaveResponse.from(deviceRepository.save(device));
    }

    @Transactional(readOnly = true)
    public List<DeviceGroupResponse> groups(String kind) {
        String normalized = optional(kind);
        if (normalized != null) normalized = normalized.toUpperCase(Locale.ROOT);
        if (normalized != null && !Set.of("EXAM", "LAB").contains(normalized)) throw new BusinessException(400, "Invalid resource kind");
        String sql = "select group_code, group_name, resource_kind, required_device_count from diagnostic_device_group "
                + (normalized == null ? "" : "where resource_kind=?1 ") + "order by resource_kind, group_code";
        var query = entityManager.createNativeQuery(sql);
        if (normalized != null) query.setParameter(1, normalized);
        List<DeviceGroupResponse> result = new java.util.ArrayList<>();
        for (Object rowObject : query.getResultList()) {
            Object[] row = (Object[]) rowObject;
            String code = String.valueOf(row[0]);
            List<MedicalDevice> members = deviceRepository.findAll().stream().filter(d -> code.equals(d.getGroupCode())).toList();
            long available = members.stream().filter(d -> "ENABLED".equals(d.getStatus()) && Boolean.TRUE.equals(d.getCategory().getEnabled())
                    && !usageRecordRepository.existsByDeviceIdAndResultStatus(d.getId(), "PROCESSING")).count();
            long busy = members.stream().filter(d -> usageRecordRepository.existsByDeviceIdAndResultStatus(d.getId(), "PROCESSING")).count();
            result.add(new DeviceGroupResponse(code, String.valueOf(row[1]), String.valueOf(row[2]), ((Number) row[3]).intValue(),
                    members.size(), available, busy, members.size() - available - busy));
        }
        return result;
    }

    @Transactional
    public DeviceStatusResponse updateDeviceStatus(DeviceStatusRequest request) {
        MedicalDevice device = deviceRepository.findById(requiredId(request.deviceId(), "deviceId is required"))
                .orElseThrow(() -> new BusinessException(404, "Device not found"));
        device.setStatus(normalizeStatus(request.status()));
        return DeviceStatusResponse.from(deviceRepository.save(device));
    }

    @Transactional(readOnly = true)
    public MaintenanceListResponse maintenanceList() {
        return maintenanceList(null);
    }

    @Transactional(readOnly = true)
    public MaintenanceListResponse maintenanceList(Long deviceId) {
        List<MaintenanceItemResponse> items = maintenanceRepository.findAll(Sort.by(Sort.Direction.DESC, "maintenanceTime"))
                .stream()
                .filter(m -> deviceId == null || m.getDevice().getId().equals(deviceId))
                .map(m -> new MaintenanceItemResponse(
                        m.getId(), m.getDevice().getId(), m.getDevice().getDeviceName(),
                        m.getMaintenanceType(), m.getDescription(), m.getResult(),
                        m.getOperatorName(), m.getMaintenanceTime(), m.getNextMaintenanceDate(),
                        m.getRemark(), m.getDevice().getStatus()))
                .toList();
        return new MaintenanceListResponse(items);
    }

    @Transactional
    public MaintenanceSaveResponse saveMaintenance(MaintenanceSaveRequest request) {
        MedicalDevice device = deviceRepository.findById(requiredId(request.deviceId(), "deviceId is required"))
                .orElseThrow(() -> new BusinessException(404, "Device not found"));
        MedicalDeviceMaintenance maintenance = new MedicalDeviceMaintenance(
                device,
                required(request.maintenanceType(), "Maintenance type is required").toUpperCase(Locale.ROOT),
                optional(request.description()),
                optional(request.result()),
                optional(request.operatorName()),
                request.maintenanceTime() == null ? LocalDateTime.now() : request.maintenanceTime(),
                request.nextMaintenanceDate(),
                optional(request.remark())
        );
        MedicalDeviceMaintenance saved = maintenanceRepository.save(maintenance);
        return new MaintenanceSaveResponse(saved.getId(), device.getId(), device.getDeviceName(),
                saved.getMaintenanceType(), saved.getResult(), saved.getMaintenanceTime(), device.getStatus());
    }

    /**
     * Records the physical device used by a completed exam. Device selection is
     * derived from the exam item category because the legacy exam workflow has
     * no device selector. The operation is idempotent per exam order.
     */
    @Transactional
    public void recordExamUsage(Long examOrderId, String examOrderNo, String patientName,
                                String doctorName, String itemName, String itemCategory,
                                LocalDateTime usedAt) {
        if (examOrderId == null || usageRecordRepository.existsByExamOrderId(examOrderId)) {
            return;
        }
        if (examRequirements == null || itemName == null) {
            return;
        }
        ExamDeviceRequirement requirement = examRequirements.findByExamItemName(itemName).orElse(null);
        if (requirement == null) return;
        MedicalDevice device = deviceRepository
                .findFirstByStatusAndGroupCodeOrderByIdAsc("ENABLED", requirement.getGroupCode())
                .orElse(null);
        if (device == null) {
            return;
        }
        usageRecordRepository.save(new MedicalDeviceUsageRecord(
                device, examOrderId, examOrderNo, patientName, doctorName,
                usedAt == null ? LocalDateTime.now() : usedAt, "COMPLETED"));
    }

    @Transactional(readOnly = true)
    public UsageRecordPageResponse usageRecords(Long deviceId, LocalDate startDate, LocalDate endDate,
                                                String patientName, Integer page, Integer pageSize) {
        String normalizedPatient = optional(patientName);
        LocalDateTime start = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime end = endDate == null ? null : endDate.atTime(LocalTime.MAX);
        int currentPage = page == null || page < 1 ? 1 : page;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 200);
        List<UsageRecordResponse> all = usageRecordRepository.findAll(Sort.by(Sort.Direction.DESC, "usedAt")).stream()
                .filter(record -> deviceId == null || record.getDevice().getId().equals(deviceId))
                .filter(record -> start == null || !record.getUsedAt().isBefore(start))
                .filter(record -> end == null || !record.getUsedAt().isAfter(end))
                .filter(record -> normalizedPatient == null || contains(record.getPatientName(), normalizedPatient))
                .map(MedicalDeviceManagementService::toUsageResponse)
                .toList();
        int total = all.size();
        int from = Math.min((currentPage - 1) * size, total);
        int to = Math.min(from + size, total);
        return new UsageRecordPageResponse(total, all.subList(from, to));
    }

    public DeviceStatisticsResponse statistics(LocalDate startDate, LocalDate endDate, Long departmentId,
                                               Long categoryId) {
        LocalDateTime start = startDate == null ? LocalDate.now().minusDays(30).atStartOfDay() : startDate.atStartOfDay();
        LocalDateTime end = endDate == null ? LocalDateTime.now() : endDate.atTime(LocalTime.MAX);
        List<MedicalDevice> filtered = deviceRepository.findAll().stream()
                .filter(device -> departmentId == null || device.getDepartmentId().equals(departmentId))
                .filter(device -> categoryId == null || device.getCategory().getId().equals(categoryId))
                .toList();
        Set<Long> deviceIds = filtered.stream().map(MedicalDevice::getId).collect(Collectors.toSet());
        long total = filtered.size();
        long enabled = filtered.stream().filter(device -> "ENABLED".equals(device.getStatus())).count();
        long maintenance = filtered.stream().filter(device -> "MAINTENANCE".equals(device.getStatus())).count();
        long abnormal = filtered.stream().filter(device -> "ABNORMAL".equals(device.getStatus())).count();
        long usageCount = usageRecordRepository.findAll().stream()
                .filter(record -> "DOCTOR_WORKFLOW".equals(record.getSource()))
                .filter(record -> deviceIds.contains(record.getDevice().getId()))
                .filter(record -> !record.getUsedAt().isBefore(start) && !record.getUsedAt().isAfter(end))
                .count();
        long maintenanceCount = maintenanceRepository.findAll().stream()
                .filter(record -> deviceIds.contains(record.getDevice().getId()))
                .filter(record -> !record.getMaintenanceTime().isBefore(start) && !record.getMaintenanceTime().isAfter(end))
                .count();
        long usedDevices = usageRecordRepository.findAll().stream()
                .filter(record -> "DOCTOR_WORKFLOW".equals(record.getSource()))
                .filter(record -> deviceIds.contains(record.getDevice().getId()))
                .filter(record -> !record.getUsedAt().isBefore(start) && !record.getUsedAt().isAfter(end))
                .map(record -> record.getDevice().getId()).distinct().count();
        double usageRate = total == 0 ? 0 : Math.round(usedDevices * 100.0 / total) / 100.0;
        List<TopDeviceResponse> topDevices = filtered.stream()
                .map(device -> new TopDeviceResponse(device.getId(), device.getDeviceName(),
                        usageRecordRepository.findAll().stream()
                .filter(record -> "DOCTOR_WORKFLOW".equals(record.getSource()))
                                .filter(record -> device.getId().equals(record.getDevice().getId()))
                                .filter(record -> !record.getUsedAt().isBefore(start) && !record.getUsedAt().isAfter(end))
                                .count()))
                .sorted(Comparator.comparingLong(TopDeviceResponse::usageCount).reversed())
                .limit(5)
                .toList();
        return new DeviceStatisticsResponse(total, usageCount, enabled, maintenance, abnormal, usageRate, maintenanceCount,
                abnormal, topDevices);
    }

    private DeviceCategoryResponse toCategoryResponse(MedicalDeviceCategory category) {
        return new DeviceCategoryResponse(category.getId(), category.getCategoryName(), category.getCategoryCode(),
                category.getEnabled(), deviceRepository.countByCategoryId(category.getId()), category.getRemark());
    }

    private DeviceResponse toDeviceResponse(MedicalDevice device) {
        return new DeviceResponse(device.getId(), device.getDeviceCode(), device.getDeviceName(), device.getGroupCode(), device.getGroupName(),
                device.getCategory().getId(), device.getCategory().getCategoryName(), device.getDepartmentId(),
                device.getDepartmentName(), device.getManufacturer(), device.getModel(), device.getLocation(),
                device.getStatus(), device.getPurchaseDate(), lastMaintenanceAt(device.getId()),
                usageRecordRepository.countByDeviceIdAndSource(device.getId(), "DOCTOR_WORKFLOW"), maintenanceRepository.countByDeviceId(device.getId()),
                "ABNORMAL".equals(device.getStatus()) ? 1 : 0);
    }

    private DeviceDetailResponse toDeviceDetail(MedicalDevice device) {
        DeviceResponse base = toDeviceResponse(device);
        return new DeviceDetailResponse(base.deviceId(), base.deviceCode(), base.deviceName(), base.groupCode(), base.groupName(), base.categoryId(),
                base.categoryName(), base.departmentId(), base.departmentName(), base.manufacturer(), base.model(),
                base.location(), base.status(), base.purchaseDate(), base.lastMaintenanceAt(), base.usageCount(),
                base.maintenanceCount(), base.abnormalCount(), device.getRemark(), device.getCreatedAt(),
                device.getUpdatedAt());
    }

    public static UsageRecordResponse toUsageResponse(MedicalDeviceUsageRecord record) {
        return new UsageRecordResponse(record.getId(), record.getDevice().getId(), record.getDevice().getDeviceName(),
                record.getExamOrderId(), record.getExamOrderNo(), record.getPatientName(), record.getDoctorName(),
                record.getUsedAt(), record.getResultStatus(), record.getSource(), record.getDoctorId(),
                record.getOperatorAccountId(), record.getOperatorName(), record.getCompletedByAccountId(),
                record.getCompletedByName(), record.getCompletedAt(), record.getDuration());
    }

    private LocalDateTime lastMaintenanceAt(Long deviceId) {
        return maintenanceRepository.findFirstByDeviceIdOrderByMaintenanceTimeDesc(deviceId)
                .map(MedicalDeviceMaintenance::getMaintenanceTime)
                .orElse(null);
    }

    private boolean matchesKeyword(MedicalDevice device, String keyword) {
        if (keyword == null) {
            return true;
        }
        return contains(device.getDeviceCode(), keyword)
                || contains(device.getDeviceName(), keyword)
                || contains(device.getManufacturer(), keyword)
                || contains(device.getModel(), keyword);
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    private String normalizeStatus(String value) {
        String status = required(value, "Device status is required").toUpperCase(Locale.ROOT);
        if (!DEVICE_STATUSES.contains(status)) {
            throw new BusinessException(400, "Invalid device status");
        }
        return status;
    }

    private Long requiredId(Long value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }

    private String required(String value, String message) {
        String normalized = optional(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private String optional(String value) {
        return value == null ? null : value.trim();
    }

    public record DeviceCategoryResponse(Long categoryId, String categoryName, String categoryCode, Boolean enabled,
                                         long deviceCount, String remark) {
    }

    public record DeviceCategorySaveRequest(Long categoryId, String categoryName, String categoryCode,
                                            Boolean enabled, String remark) {
    }

    public record DeviceCategorySaveResponse(Long categoryId, String categoryName, String categoryCode,
                                             Boolean enabled, LocalDateTime updatedAt) {
        static DeviceCategorySaveResponse from(MedicalDeviceCategory category) {
            return new DeviceCategorySaveResponse(category.getId(), category.getCategoryName(),
                    category.getCategoryCode(), category.getEnabled(), category.getUpdatedAt());
        }
    }

    public record DeviceCategoryStatusRequest(Long categoryId, Boolean enabled, String remark) {
    }

    public record DeviceCategoryStatusResponse(Long categoryId, Boolean enabled, LocalDateTime updatedAt) {
        static DeviceCategoryStatusResponse from(MedicalDeviceCategory category) {
            return new DeviceCategoryStatusResponse(category.getId(), category.getEnabled(), category.getUpdatedAt());
        }
    }

    public record DevicePageResponse(int total, List<DeviceResponse> items) {
    }

    public record DeviceResponse(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                 String categoryName, Long departmentId, String departmentName, String manufacturer,
                                 String model, String location, String status, LocalDate purchaseDate,
                                 LocalDateTime lastMaintenanceAt, long usageCount, long maintenanceCount,
                                 long abnormalCount) {
    }

    public record DeviceDetailResponse(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                       String categoryName, Long departmentId, String departmentName,
                                       String manufacturer, String model, String location, String status,
                                       LocalDate purchaseDate, LocalDateTime lastMaintenanceAt, long usageCount,
                                       long maintenanceCount, long abnormalCount, String remark,
                                       LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record DeviceSaveRequest(Long deviceId, String deviceCode, String deviceName, String groupCode, Long categoryId,
                                    Long departmentId, String manufacturer, String model, String location,
                                    String status, LocalDate purchaseDate, String remark) {
    }

    public record DeviceSaveResponse(Long deviceId, String deviceCode, String deviceName, String categoryName,
                                     String departmentName, String status, LocalDateTime updatedAt) {
        static DeviceSaveResponse from(MedicalDevice device) {
            return new DeviceSaveResponse(device.getId(), device.getDeviceCode(), device.getDeviceName(),
                    device.getCategory().getCategoryName(), device.getDepartmentName(), device.getStatus(),
                    device.getUpdatedAt());
        }
    }

    public record DeviceGroupResponse(String groupCode, String groupName, String resourceKind, int requiredDeviceCount,
                                      long totalCount, long availableCount, long busyCount, long unavailableCount) {}

    public record DeviceStatusRequest(Long deviceId, String status, String remark) {
    }

    public record DeviceStatusResponse(Long deviceId, String status, LocalDateTime updatedAt) {
        static DeviceStatusResponse from(MedicalDevice device) {
            return new DeviceStatusResponse(device.getId(), device.getStatus(), device.getUpdatedAt());
        }
    }

    public record MaintenanceSaveRequest(Long maintenanceId, Long deviceId, String maintenanceType,
                                         String description, String result, String operatorName,
                                         LocalDateTime maintenanceTime, LocalDate nextMaintenanceDate,
                                         String remark) {
    }

    public record MaintenanceSaveResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String result, LocalDateTime maintenanceTime,
                                          String deviceStatus) {
    }

    public record MaintenanceListResponse(List<MaintenanceItemResponse> items) {
    }

    public record MaintenanceItemResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String description, String result,
                                          String operatorName, LocalDateTime maintenanceTime,
                                          LocalDate nextMaintenanceDate, String remark, String deviceStatus) {
    }

    public record UsageRecordPageResponse(int total, List<UsageRecordResponse> items) {
    }

    public record UsageRecordResponse(Long usageId, Long deviceId, String deviceName, Long examOrderId,
                                      String examOrderNo, String patientName, String doctorName,
                                      LocalDateTime usedAt, String resultStatus, String source, Long doctorId, Long operatorAccountId,
                                      String operatorName, Long completedByAccountId, String completedByName,
                                      LocalDateTime completedAt, Long duration) {
    }

    public record DeviceStatisticsResponse(long totalDevices, long usageCount, long enabledDevices, long maintenanceDevices,
                                           long abnormalDevices, double usageRate, long maintenanceCount,
                                           long abnormalCount, List<TopDeviceResponse> topDevices) {
    }

    public record TopDeviceResponse(Long deviceId, String deviceName, long usageCount) {
    }
}
