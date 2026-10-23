package com.cloudbrain.ai.prompt.repository;

import com.cloudbrain.ai.prompt.domain.AiPromptTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiPromptTemplateRepository extends JpaRepository<AiPromptTemplate, Long> {

    boolean existsByScene(String scene);

    Optional<AiPromptTemplate> findBySceneAndEnabledTrue(String scene);
}
