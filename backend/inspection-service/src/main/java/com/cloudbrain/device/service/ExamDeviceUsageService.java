package com.cloudbrain.device.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.device.domain.MedicalDeviceUsageRecord;
import com.cloudbrain.device.repository.MedicalDeviceRepository;
import com.cloudbrain.device.repository.MedicalDeviceUsageRecordRepository;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ExamDeviceUsageService {
    public static final String SOURCE = "DOCTOR_WORKFLOW";

    private final MedicalDeviceRepository devices;
    private final MedicalDeviceUsageRecordRepository records;
    private final ExamOrderRepository orders;
    private final AuthInternalClient auth;

    public ExamDeviceUsageService(MedicalDeviceRepository devices,
                                  MedicalDeviceUsageRecordRepository records,
                                  ExamOrderRepository orders,
                                  AuthInternalClient auth) {
        this.devices = devices;
        this.records = records;
        this.orders = orders;
        this.auth = auth;
    }

    private AuthInternalClient.DoctorAccountSummary actor(DoctorAccount account) {
        if (account == null || account.getId() == null) {
            throw new BusinessException(401, "医生未登录");
        }
        var actor = auth.doctorAccount(account.getId());
        if (!"exam".equals(actor.roleId()) || !Boolean.TRUE.equals(actor.enabled())) {
            throw new BusinessException(403, "仅启用的检查医生可操作设备使用记录");
        }
        return actor;
    }

    @Transactional(readOnly = true)
    public List<DeviceOption> available(DoctorAccount account) {
        actor(account);
        return devices.findAll().stream()
                .filter(device -> "ENABLED".equals(device.getStatus())
                        && Boolean.TRUE.equals(device.getCategory().getEnabled()))
                .filter(device -> !records.existsByDeviceIdAndSourceAndResultStatus(
                        device.getId(), SOURCE, "PROCESSING"))
                .map(device -> new DeviceOption(device.getId(), device.getDeviceCode(), device.getDeviceName(),
                        device.getCategory().getCategoryName(), device.getDepartmentName(), device.getLocation()))
                .toList();
    }

    @Transactional(readOnly = true)
    public MedicalDeviceManagementService.UsageRecordResponse usage(DoctorAccount account, Long orderId) {
        actor(account);
        if (orderId == null || !orders.existsById(orderId)) {
            throw new BusinessException(404, "检查申请不存在");
        }
        return records.findByExamOrderIdAndSource(orderId, SOURCE)
                .map(MedicalDeviceManagementService::toUsageResponse)
                .orElse(null);
    }

    @Transactional
    public void start(DoctorAccount account, ExamOrder order, Long deviceId) {
        var operator = actor(account);
        if (deviceId == null) {
            throw new BusinessException("请选择实际使用的设备");
        }
        var existing = records.findByExamOrderIdAndSource(order.getId(), SOURCE);
        if (existing.isPresent()) {
            if (!existing.get().getDevice().getId().equals(deviceId)) {
                throw new BusinessException("本次检查已关联其他设备，不能重复登记");
            }
            return;
        }
        var device = devices.lock(deviceId)
                .orElseThrow(() -> new BusinessException(404, "设备不存在"));
        if (!"ENABLED".equals(device.getStatus()) || !Boolean.TRUE.equals(device.getCategory().getEnabled())) {
            throw new BusinessException("设备或分类已停用、维修或异常，不可使用");
        }
        if (records.existsByDeviceIdAndSourceAndResultStatus(deviceId, SOURCE, "PROCESSING")) {
            throw new BusinessException("该设备正在使用，请刷新后选择空闲设备");
        }
        records.save(new MedicalDeviceUsageRecord(device, order, operator.doctorAccountId(), operator.name()));
    }

    @Transactional
    public void bindProcessing(DoctorAccount account, Long orderId, Long deviceId) {
        actor(account);
        if (orderId == null) {
            throw new BusinessException("检查申请不能为空");
        }
        var order = orders.lock(orderId)
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));
        if (!"PROCESSING".equals(order.getStatus())) {
            throw new BusinessException("仅进行中的检查可登记设备");
        }
        start(account, order, deviceId);
    }

    @Transactional
    public void complete(DoctorAccount account, ExamOrder order) {
        var operator = actor(account);
        var record = records.findByExamOrderIdAndSource(order.getId(), SOURCE)
                .orElseThrow(() -> new BusinessException("请先登记实际使用的设备"));
        record.complete(operator.doctorAccountId(), operator.name(), order.getCompletedAt());
    }

    public void requireRegistered(ExamOrder order) {
        if (records.findByExamOrderIdAndSource(order.getId(), SOURCE).isEmpty()) {
            throw new BusinessException("请先登记实际使用的设备");
        }
    }

    public record DeviceOption(Long deviceId, String deviceCode, String deviceName, String categoryName,
                               String departmentName, String location) {
    }
}
