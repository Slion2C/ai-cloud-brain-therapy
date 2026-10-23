package com.cloudbrain.device.repository;

import com.cloudbrain.device.domain.MedicalDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MedicalDeviceRepository extends JpaRepository<MedicalDevice, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select d from MedicalDevice d where d.id = :id")
    Optional<MedicalDevice> lock(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<MedicalDevice> findByDeviceCode(String deviceCode);

    Optional<MedicalDevice> findFirstByStatusAndCategory_CategoryCodeOrderByIdAsc(String status, String categoryCode);

    Optional<MedicalDevice> findFirstByStatusAndGroupCodeOrderByIdAsc(String status, String groupCode);

    boolean existsByCategoryId(Long categoryId);

    long countByCategoryId(Long categoryId);

    long countByStatus(String status);

    long countByStatusIn(List<String> statuses);
}
