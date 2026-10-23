package com.cloudbrain.rule.repository;

import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClinicalIndicatorRuleRepository extends JpaRepository<ClinicalIndicatorRule, Long> {

    Optional<ClinicalIndicatorRule> findByResultTypeAndItemNameAndIndicatorName(String resultType, String itemName,
                                                                                String indicatorName);

    List<ClinicalIndicatorRule> findByEnabledTrue();
}
