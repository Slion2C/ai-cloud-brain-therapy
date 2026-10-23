package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagKnowledge;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RagMatchScorer {

    private static final List<String> HIGH_RISK_WORDS = List.of("胸痛", "呼吸困难", "麻木", "意识不清", "剧烈疼痛");
    private static final List<String> RESPIRATORY_WORDS = List.of("咳嗽", "呼吸困难", "气短", "咽痛", "发热");

    public double score(RagKnowledge knowledge, String normalizedText, TriageRagSearchRequest request, double vectorScore) {
        double score = vectorScore;
        if (contains(normalizedText, knowledge.getPrimaryKeyword())) {
            score += 10;
        }
        if (matchesSynonym(normalizedText, knowledge.getSynonymsJson())) {
            score += 7;
        }
        if (HIGH_RISK_WORDS.stream().anyMatch(word -> contains(normalizedText, word))) {
            score += 8;
        }
        if (request.painLevel() != null && request.painLevel() >= 7) {
            score += 5;
        }
        if (Boolean.TRUE.equals(request.fever()) && RESPIRATORY_WORDS.stream().anyMatch(word -> contains(normalizedText, word))) {
            score += 4;
        }
        score += knowledge.getPriority() == null ? 0 : knowledge.getPriority();
        return score;
    }

    private boolean contains(String text, String keyword) {
        return text != null && keyword != null && text.contains(keyword);
    }

    private boolean matchesSynonym(String text, String synonymsJson) {
        if (text == null || synonymsJson == null || synonymsJson.isBlank()) {
            return false;
        }
        String cleaned = synonymsJson.replace("[", "").replace("]", "").replace("\"", "");
        for (String synonym : cleaned.split(",")) {
            if (!synonym.isBlank() && text.contains(synonym.trim())) {
                return true;
            }
        }
        return false;
    }
}
