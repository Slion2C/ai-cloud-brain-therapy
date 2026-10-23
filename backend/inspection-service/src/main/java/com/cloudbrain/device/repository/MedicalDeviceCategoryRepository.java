package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDeviceCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MedicalDeviceCategoryRepository extends JpaRepository<MedicalDeviceCategory, Long> {

    Optional<MedicalDeviceCategory> findByCategoryCode(String categoryCode);

    Optional<MedicalDeviceCategory> findByCategoryName(String categoryName);

    boolean existsByCategoryCode(String categoryCode);

    List<MedicalDeviceCategory> findByEnabledOrderByIdAsc(Boolean enabled);
}
