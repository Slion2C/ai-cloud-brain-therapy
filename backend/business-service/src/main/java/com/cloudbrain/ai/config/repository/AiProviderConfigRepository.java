package com.cloudbrain.ai.config.repository;

import com.cloudbrain.ai.config.domain.AiProviderConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiProviderConfigRepository extends JpaRepository<AiProviderConfig, Long> {

    Optional<AiProviderConfig> findByConfigType(String configType);
}
