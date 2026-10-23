package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDeviceUsageRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface MedicalDeviceUsageRecordRepository extends JpaRepository<MedicalDeviceUsageRecord, Long> {

    java.util.Optional<MedicalDeviceUsageRecord> findByExamOrderIdAndSource(Long orderId, String source);
    java.util.Optional<MedicalDeviceUsageRecord> findByLabOrderIdAndSource(Long orderId, String source);
    boolean existsByDeviceIdAndSourceAndResultStatus(Long deviceId, String source, String resultStatus);
    boolean existsByDeviceIdAndResultStatus(Long deviceId, String resultStatus);
    long countByDeviceIdAndSource(Long deviceId, String source);

    long countByDeviceId(Long deviceId);

    boolean existsByExamOrderId(Long examOrderId);

    long countByUsedAtBetween(LocalDateTime start, LocalDateTime end);

    List<MedicalDeviceUsageRecord> findTop5ByOrderByUsedAtDesc();
}
