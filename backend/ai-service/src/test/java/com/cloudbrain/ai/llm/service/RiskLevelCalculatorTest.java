package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖风险等级计算的规则引擎 + RAG 融合逻辑
 * 正常、异常、边界三种场景
 */
class RiskLevelCalculatorTest {

    private RiskLevelCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new RiskLevelCalculator();
    }

    // ──────────────────────────────────────────────
    // 辅助方法
    // ──────────────────────────────────────────────

    private TriageAiRequest request(Integer painLevel, Boolean fever, String symptomDescription) {
        return new TriageAiRequest(
                symptomDescription, "1天", 30, "男",
                null, null, null, fever, painLevel, List.of()
        );
    }

    private RagKnowledgeHit hit(String riskLevel) {
        return new RagKnowledgeHit(1L, "triage", "keyword", "title",
                "content", "科室", riskLevel, 10.0, true);
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 基于规则判定
    // ──────────────────────────────────────────────

    @Test
    void painLevel8OrAboveIsHighRisk() {
        TriageAiRequest request = request(8, false, "头痛");
        String result = calculator.calculate(request, null);

        assertThat(result).isEqualTo("高风险");
    }

    @Test
    void painLevel9IsHighRisk() {
        TriageAiRequest request = request(9, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("高风险");
    }

    @Test
    void painLevel10IsHighRisk() {
        TriageAiRequest request = request(10, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("高风险");
    }

    @Test
    void painLevel5To7IsMediumRisk() {
        TriageAiRequest request = request(5, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");

        request = request(6, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");

        request = request(7, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void feverWithChestSymptomsIsMediumRisk() {
        TriageAiRequest request = request(null, true, "发热伴随胸闷");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void feverWithDyspneaIsMediumRisk() {
        TriageAiRequest request = request(null, true, "发热伴呼吸困难");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void feverWithoutRespiratorySymptomsIsLowRisk() {
        TriageAiRequest request = request(null, true, "发热伴头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    @Test
    void lowPainWithoutOtherSymptomsIsLowRisk() {
        TriageAiRequest request = request(3, false, "轻微头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    // ──────────────────────────────────────────────
    // 正常场景 — RAG 知识库融合（取较高风险）
    // ──────────────────────────────────────────────

    @Test
    void ragHighRiskWithRuleLowRiskReturnsHigh() {
        TriageAiRequest request = request(1, false, "轻微头痛");
        // RAG 命中高风险，规则判定低风险 → 取高风险
        assertThat(calculator.calculate(request, hit("高风险"))).isEqualTo("高风险");
    }

    @Test
    void ragMediumRiskWithRuleLowRiskReturnsMedium() {
        TriageAiRequest request = request(1, false, "轻微咳嗽");
        assertThat(calculator.calculate(request, hit("中风险"))).isEqualTo("中风险");
    }

    @Test
    void ragHighRiskWithRuleMediumRiskReturnsHigh() {
        TriageAiRequest request = request(5, false, "头痛");
        assertThat(calculator.calculate(request, hit("高风险"))).isEqualTo("高风险");
    }

    @Test
    void nullPrimaryHitFallsBackToRuleOnly() {
        TriageAiRequest request = request(1, false, "流鼻涕");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void nullPainLevelDoesNotThrow() {
        // painLevel 为 null，所有 >= 比较短路
        TriageAiRequest request = request(null, null, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    @Test
    void nullSymptomDescriptionDoesNotThrow() {
        // symptomDescription 为 null，containsRespiratoryOrChestRisk 返回 false
        TriageAiRequest request = request(null, true, null);
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    @Test
    void negativePainLevelIsTreatedAsLow() {
        // -1 小于 5 且小于 8，因此走低风险
        TriageAiRequest request = request(-1, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void painLevelExactly4IsLowRisk() {
        // 4 < 5，低风险
        TriageAiRequest request = request(4, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    @Test
    void painLevelExactly5IsMediumRisk() {
        // 5 >= 5，中风险
        TriageAiRequest request = request(5, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void painLevelExactly7IsMediumRisk() {
        TriageAiRequest request = request(7, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void painLevelExactly8IsHighRisk() {
        TriageAiRequest request = request(8, false, "头痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("高风险");
    }

    @Test
    void ragWithHighRiskVariants() {
        // 测试 normalizeRiskLevel 的各种变体
        TriageAiRequest request = request(1, false, "流鼻涕");

        assertThat(calculator.calculate(request, hit("高"))).isEqualTo("高风险");
        assertThat(calculator.calculate(request, hit("高危"))).isEqualTo("高风险");
        assertThat(calculator.calculate(request, null)).isEqualTo("低风险");
    }

    @Test
    void ragWithBlankRiskLevelDefaultsToLow() {
        TriageAiRequest request = request(1, false, "流鼻涕");

        assertThat(calculator.calculate(request, hit(""))).isEqualTo("低风险");
        assertThat(calculator.calculate(request, hit("  "))).isEqualTo("低风险");
        assertThat(calculator.calculate(request, hit(null))).isEqualTo("低风险");
    }

    @Test
    void feverWithChestPainSymptomDescription() {
        TriageAiRequest request = request(null, true, "胸痛");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    @Test
    void feverWithShortnessOfBreath() {
        TriageAiRequest request = request(null, true, "气短");
        assertThat(calculator.calculate(request, null)).isEqualTo("中风险");
    }

    // ──────────────────────────────────────────────
    // explain() 测试
    // ──────────────────────────────────────────────

    @Test
    void explainHighRiskDueToPainLevel() {
        TriageAiRequest request = request(9, false, "头痛");
        String explanation = calculator.explain(request, null, "高风险");

        assertThat(explanation).contains("疼痛等级").contains("8");
    }

    @Test
    void explainLowRiskDefaultMessage() {
        TriageAiRequest request = request(1, false, "流鼻涕");
        String explanation = calculator.explain(request, null, "低风险");

        assertThat(explanation).contains("普通门诊").contains("全科");
    }

    @Test
    void explainMediumRiskDueToFeverAndChest() {
        TriageAiRequest request = request(null, true, "胸闷");
        String explanation = calculator.explain(request, null, "中风险");

        assertThat(explanation).contains("发热");
    }
}
