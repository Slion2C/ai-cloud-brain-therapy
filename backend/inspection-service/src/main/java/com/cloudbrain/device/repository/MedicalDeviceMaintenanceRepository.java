package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDeviceMaintenance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MedicalDeviceMaintenanceRepository extends JpaRepository<MedicalDeviceMaintenance, Long> {

    long countByDeviceId(Long deviceId);

    long countByMaintenanceTimeBetween(LocalDateTime start, LocalDateTime end);

    Optional<MedicalDeviceMaintenance> findFirstByDeviceIdOrderByMaintenanceTimeDesc(Long deviceId);

    List<MedicalDeviceMaintenance> findTop5ByDeviceIdOrderByMaintenanceTimeDesc(Long deviceId);
}
