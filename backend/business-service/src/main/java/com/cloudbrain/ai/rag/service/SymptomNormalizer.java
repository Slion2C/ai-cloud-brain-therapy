package com.cloudbrain.ai.rag.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SymptomNormalizer {

    private final Map<String, String> replacements = new LinkedHashMap<>();

    public SymptomNormalizer() {
        replacements.put("胸口发闷", "胸闷");
        replacements.put("胸口闷", "胸闷");
        replacements.put("憋气", "气短");
        replacements.put("喘不上气", "呼吸困难");
        replacements.put("发烧", "发热");
        replacements.put("肚子疼", "腹痛");
        replacements.put("拉肚子", "腹泻");
    }

    public String normalize(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String normalized = text.trim();
        for (Map.Entry<String, String> replacement : replacements.entrySet()) {
            normalized = normalized.replace(replacement.getKey(), replacement.getValue());
        }
        return normalized;
    }
}
