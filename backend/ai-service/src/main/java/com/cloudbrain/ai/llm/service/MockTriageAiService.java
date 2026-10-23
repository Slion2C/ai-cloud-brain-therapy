package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import org.springframework.stereotype.Service;

import java.util.Comparator;

@Service
public class MockTriageAiService {

    private static final String DEFAULT_DEPARTMENT = "全科医学科";

    private final RiskLevelCalculator riskLevelCalculator;
    private final TriageSuggestionBuilder suggestionBuilder;

    public MockTriageAiService(RiskLevelCalculator riskLevelCalculator,
                               TriageSuggestionBuilder suggestionBuilder) {
        this.riskLevelCalculator = riskLevelCalculator;
        this.suggestionBuilder = suggestionBuilder;
    }

    public TriageAiResult analyze(TriageAiRequest request, TriageAiResult failedModelResult) {
        RagKnowledgeHit primaryHit = primaryHit(request);
        String departmentName = primaryHit == null || blank(primaryHit.departmentName())
                ? DEFAULT_DEPARTMENT
                : primaryHit.departmentName();
        String riskLevel = riskLevelCalculator.calculate(request, primaryHit);
        String reason = buildReason(primaryHit, riskLevelCalculator.explain(request, primaryHit, riskLevel), failedModelResult);
        return TriageAiResult.success(
                departmentName,
                riskLevel,
                reason,
                suggestionBuilder.build(riskLevel),
                false,
                failedModelResult == null ? "mock-rule" : failedModelResult.model(),
                buildRawResponse(failedModelResult)
        );
    }

    private RagKnowledgeHit primaryHit(TriageAiRequest request) {
        return request.ragHits().stream()
                .max(Comparator.comparingDouble(RagKnowledgeHit::score))
                .orElse(null);
    }

    private String buildReason(RagKnowledgeHit primaryHit, String riskReason, TriageAiResult failedModelResult) {
        StringBuilder reason = new StringBuilder();
        reason.append("真实大模型暂不可用，已使用本地知识库和规则库生成分诊建议。");
        if (failedModelResult != null && !blank(failedModelResult.errorMessage())) {
            reason.append("模型失败原因：").append(failedModelResult.errorMessage()).append("。");
        }
        if (primaryHit == null) {
            reason.append("未命中明确专科知识，默认推荐全科医学科进行初步评估。");
        } else {
            reason.append("本地知识库最高命中关键词“")
                    .append(primaryHit.primaryKeyword())
                    .append("”，推荐科室为")
                    .append(primaryHit.departmentName())
                    .append("。");
        }
        reason.append(riskReason);
        return reason.toString();
    }

    private String buildRawResponse(TriageAiResult failedModelResult) {
        if (failedModelResult == null || blank(failedModelResult.errorMessage())) {
            return "Mock / 规则库降级生成";
        }
        return "Mock / 规则库降级生成，原始失败原因：" + failedModelResult.errorMessage();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
