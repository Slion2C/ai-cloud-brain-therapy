package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MedicalDeviceRepository extends JpaRepository<MedicalDevice, Long> {

    Optional<MedicalDevice> findByDeviceCode(String deviceCode);

    boolean existsByCategoryId(Long categoryId);

    long countByCategoryId(Long categoryId);

    long countByStatus(String status);

    long countByStatusIn(List<String> statuses);
}
