package com.cloudbrain.labworkflow;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Capability aware laboratory device registration for the modern lab workspace. */
@Service
public class LabDeviceService {
    public static final String SOURCE = "LAB_WORKFLOW";
    private final JdbcTemplate jdbc;
    public LabDeviceService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private void authorize(DoctorAccount account) {
        if (account == null || !Boolean.TRUE.equals(account.getEnabled()) || !"lab".equals(account.getRoleId()))
            throw new BusinessException(403, "需要检验医生权限");
    }

    @Transactional(readOnly = true)
    public Availability availability(DoctorAccount account, Long orderId) {
        authorize(account);
        if (orderId == null) throw new BusinessException(400, "检验订单不能为空");
        List<Requirement> requirements = jdbc.query("""
            SELECT li.name item_name,r.group_code,g.group_name,COALESCE(r.required_device_count,1) required_count
            FROM lab_order o JOIN lab_item li ON li.id=o.lab_item_id
            JOIN diagnostic_lab_device_requirement r ON r.lab_item_id=li.id
            JOIN diagnostic_device_group g ON g.group_code=r.group_code WHERE o.id=?
            """, (rs,n)->new Requirement(rs.getString("item_name"),rs.getString("group_code"),
            rs.getString("group_name"),rs.getInt("required_count")), orderId);
        if (requirements.isEmpty()) throw new BusinessException(409, "该检验项目尚未配置匹配设备组");
        Requirement req=requirements.get(0);
        List<Device> devices=jdbc.query("""
            SELECT d.id,d.device_code,d.device_name,c.category_name,d.department_name,d.location,
              d.group_code,d.group_name,d.status,
              CASE WHEN d.status='ENABLED' AND c.enabled=1 AND NOT EXISTS
                (SELECT 1 FROM medical_device_usage_record u WHERE u.device_id=d.id AND u.result_status='PROCESSING')
                THEN 1 ELSE 0 END available
            FROM medical_device d JOIN medical_device_category c ON c.id=d.category_id
            WHERE d.group_code=? ORDER BY d.id
            """, (rs,n)->new Device(rs.getLong("id"),rs.getString("device_code"),rs.getString("device_name"),
            rs.getString("category_name"),rs.getString("department_name"),rs.getString("location"),
            rs.getString("group_code"),rs.getString("group_name"),rs.getString("status"),rs.getBoolean("available")), req.groupCode());
        long available=devices.stream().filter(Device::available).count();
        long busy=devices.stream().filter(d->Boolean.TRUE.equals(jdbc.queryForObject("SELECT COUNT(*)>0 FROM medical_device_usage_record WHERE device_id=? AND result_status='PROCESSING'",Boolean.class,d.id()))).count();
        return new Availability(req.itemName(),req.groupCode(),req.groupName(),req.requiredCount(),devices.size(),available,busy,Math.max(0,devices.size()-available-busy),devices);
    }

    @Transactional
    public void start(DoctorAccount account, Long orderId, Long deviceId) {
        authorize(account);
        if (deviceId == null) throw new BusinessException(400, "请选择实际使用的检验设备");
        Availability a=availability(account,orderId);
        Device selected=a.devices().stream().filter(d->d.id().equals(deviceId)).findFirst().orElseThrow(()->new BusinessException(400,"所选设备与检验项目不匹配"));
        if (!selected.available()) throw new BusinessException(409,"设备已停用或正在使用，请刷新后重试");
        int rows=jdbc.update("""
            INSERT INTO medical_device_usage_record (device_id,lab_order_id,exam_order_no,patient_name,doctor_name,used_at,result_status,source,created_at)
            SELECT ?,o.id,o.order_no,p.name,d.name,?,'PROCESSING',?,?
            FROM lab_order o JOIN patient p ON p.id=o.patient_id JOIN doctor d ON d.id=o.doctor_id
            WHERE o.id=? AND o.status='PENDING' AND NOT EXISTS
              (SELECT 1 FROM medical_device_usage_record u WHERE u.lab_order_id=o.id AND u.source=?)
            """,deviceId,LocalDateTime.now(),SOURCE,LocalDateTime.now(),orderId,SOURCE);
        if(rows==0)throw new BusinessException(409,"检验订单已开始、已完成或设备已被占用");
    }

    @Transactional
    public void complete(DoctorAccount account, Long orderId) {
        authorize(account);
        if(jdbc.update("UPDATE medical_device_usage_record SET result_status='COMPLETED',completed_at=? WHERE lab_order_id=? AND source=? AND result_status='PROCESSING'",LocalDateTime.now(),orderId,SOURCE)==0)
            throw new BusinessException(409,"请先登记实际使用的检验设备");
    }
    private record Requirement(String itemName,String groupCode,String groupName,int requiredCount){}
    public record Device(Long id,String deviceCode,String deviceName,String categoryName,String departmentName,String location,String groupCode,String groupName,String status,boolean available){}
    public record Availability(String itemName,String requiredGroupCode,String requiredGroupName,int requiredDeviceCount,long totalCount,long availableCount,long busyCount,long unavailableCount,List<Device> devices){}
}
