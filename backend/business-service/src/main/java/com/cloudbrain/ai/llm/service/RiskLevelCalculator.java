package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import org.springframework.stereotype.Service;

@Service
public class RiskLevelCalculator {

    public String calculate(TriageAiRequest request, RagKnowledgeHit primaryHit) {
        String ruleRiskLevel = calculateByRule(request);
        String ragRiskLevel = primaryHit == null ? "低风险" : normalizeRiskLevel(primaryHit.riskLevel());
        return higherRisk(ruleRiskLevel, ragRiskLevel);
    }

    public String explain(TriageAiRequest request, RagKnowledgeHit primaryHit, String riskLevel) {
        if ("高风险".equals(riskLevel)) {
            if (request.painLevel() != null && request.painLevel() >= 8) {
                return "疼痛等级达到 8 分及以上，规则库判定为高风险。";
            }
            if (primaryHit != null && "高风险".equals(normalizeRiskLevel(primaryHit.riskLevel()))) {
                return "本地知识库命中高风险分诊规则。";
            }
            return "症状组合存在较高风险，需要优先线下评估。";
        }
        if ("中风险".equals(riskLevel)) {
            if (request.painLevel() != null && request.painLevel() >= 5) {
                return "疼痛等级达到 5 分及以上，规则库判定为中风险。";
            }
            if (Boolean.TRUE.equals(request.fever()) && containsRespiratoryOrChestRisk(request.symptomDescription())) {
                return "存在发热并伴随胸闷、胸痛、气短或呼吸困难等症状，规则库判定为中风险。";
            }
            if (primaryHit != null && "中风险".equals(normalizeRiskLevel(primaryHit.riskLevel()))) {
                return "本地知识库命中中风险分诊规则。";
            }
            return "症状需要及时门诊评估，规则库判定为中风险。";
        }
        return "当前症状暂未触发高风险规则，建议普通门诊或全科咨询。";
    }

    private String calculateByRule(TriageAiRequest request) {
        if (request.painLevel() != null && request.painLevel() >= 8) {
            return "高风险";
        }
        if (request.painLevel() != null && request.painLevel() >= 5) {
            return "中风险";
        }
        if (Boolean.TRUE.equals(request.fever()) && containsRespiratoryOrChestRisk(request.symptomDescription())) {
            return "中风险";
        }
        return "低风险";
    }

    private boolean containsRespiratoryOrChestRisk(String symptomDescription) {
        if (symptomDescription == null) {
            return false;
        }
        return symptomDescription.contains("呼吸困难")
                || symptomDescription.contains("胸痛")
                || symptomDescription.contains("胸闷")
                || symptomDescription.contains("气短");
    }

    private String higherRisk(String left, String right) {
        return score(left) >= score(right) ? left : right;
    }

    private int score(String riskLevel) {
        return switch (normalizeRiskLevel(riskLevel)) {
            case "高风险" -> 3;
            case "中风险" -> 2;
            default -> 1;
        };
    }

    private String normalizeRiskLevel(String riskLevel) {
        if (riskLevel == null || riskLevel.isBlank()) {
            return "低风险";
        }
        if (riskLevel.contains("高")) {
            return "高风险";
        }
        if (riskLevel.contains("中")) {
            return "中风险";
        }
        return "低风险";
    }
}
