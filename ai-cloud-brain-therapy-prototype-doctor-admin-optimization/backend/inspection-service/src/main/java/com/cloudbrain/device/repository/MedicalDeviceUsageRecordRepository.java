package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDeviceUsageRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface MedicalDeviceUsageRecordRepository extends JpaRepository<MedicalDeviceUsageRecord, Long> {

    long countByDeviceId(Long deviceId);

    long countByUsedAtBetween(LocalDateTime start, LocalDateTime end);

    List<MedicalDeviceUsageRecord> findTop5ByOrderByUsedAtDesc();
}
