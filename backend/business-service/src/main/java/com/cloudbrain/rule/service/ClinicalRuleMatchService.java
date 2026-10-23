package com.cloudbrain.rule.service;

import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.domain.DiseaseRule;
import com.cloudbrain.rule.repository.ClinicalIndicatorRuleRepository;
import com.cloudbrain.rule.repository.DiseaseRuleRepository;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class ClinicalRuleMatchService {

    private final DiseaseRuleRepository diseaseRuleRepository;
    private final ClinicalIndicatorRuleRepository indicatorRuleRepository;

    public ClinicalRuleMatchService(DiseaseRuleRepository diseaseRuleRepository,
                                    ClinicalIndicatorRuleRepository indicatorRuleRepository) {
        this.diseaseRuleRepository = diseaseRuleRepository;
        this.indicatorRuleRepository = indicatorRuleRepository;
    }

    public List<DiseaseRule> matchDiseaseRules(String text) {
        String normalized = normalize(text);
        if (normalized.isBlank()) {
            return List.of();
        }
        return diseaseRuleRepository.findByEnabledTrue().stream()
                .filter(rule -> contains(normalized, rule.getDiseaseName())
                        || containsAny(normalized, rule.getAliases())
                        || containsAny(normalized, rule.getSymptomKeywords()))
                .limit(5)
                .toList();
    }

    public List<ClinicalIndicatorRule> matchIndicatorRules(String resultType, String itemName, String text) {
        String normalizedType = normalize(resultType);
        String normalizedItem = normalize(itemName);
        String normalizedText = normalize(join(itemName, text));
        if (normalizedText.isBlank()) {
            return List.of();
        }
        return indicatorRuleRepository.findByEnabledTrue().stream()
                .filter(rule -> normalizedType.isBlank() || normalize(rule.getResultType()).equals(normalizedType))
                .filter(rule -> normalizedItem.isBlank()
                        || normalize(rule.getItemName()).contains(normalizedItem)
                        || normalizedItem.contains(normalize(rule.getItemName()))
                        || normalizedText.contains(normalize(rule.getItemName())))
                .filter(rule -> contains(normalizedText, rule.getIndicatorName())
                        || containsAny(normalizedText, rule.getAbnormalKeywords())
                        || contains(normalizedText, rule.getItemName()))
                .limit(5)
                .toList();
    }

    private boolean containsAny(String text, String keywords) {
        return Arrays.stream(splitKeywords(keywords))
                .anyMatch(keyword -> contains(text, keyword));
    }

    private boolean contains(String text, String keyword) {
        String normalizedKeyword = normalize(keyword);
        return !normalizedKeyword.isBlank() && text.contains(normalizedKeyword);
    }

    private String[] splitKeywords(String keywords) {
        if (keywords == null || keywords.isBlank()) {
            return new String[0];
        }
        return keywords.split("[,，;；、\\s]+");
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String join(String... values) {
        return Arrays.stream(values)
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .reduce((left, right) -> left + " " + right)
                .orElse("");
    }
}
