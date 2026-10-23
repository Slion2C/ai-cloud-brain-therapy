package com.cloudbrain.rule.repository;

import com.cloudbrain.rule.domain.DiseaseRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DiseaseRuleRepository extends JpaRepository<DiseaseRule, Long> {

    Optional<DiseaseRule> findByDiseaseName(String diseaseName);

    List<DiseaseRule> findByEnabledTrue();
}
