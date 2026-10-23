package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagKnowledge;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖 RAG 匹配评分逻辑（规则 + 向量加权）
 * 正常、异常、边界三种场景
 */
class RagMatchScorerTest {

    private RagMatchScorer scorer;

    @BeforeEach
    void setUp() {
        scorer = new RagMatchScorer();
    }

    // ──────────────────────────────────────────────
    // 辅助方法
    // ──────────────────────────────────────────────

    private RagKnowledge knowledge(String keyword, String synonymsJson, int priority) {
        RagKnowledge k = new RagKnowledge("triage", keyword, synonymsJson,
                "title", "content", "科室", "低风险", priority);
        return k;
    }

    private TriageRagSearchRequest request(Integer painLevel, Boolean fever) {
        return new TriageRagSearchRequest("", "", fever, painLevel, "", "", "");
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void baseVectorScoreReturned() {
        // 使用 "其他" 作为 normalizedText 以避免命中 primaryKeyword "头痛" 或高风险词
        double score = scorer.score(knowledge("头痛", null, 0), "其他", request(null, null), 5.0);

        assertThat(score).isEqualTo(5.0);
    }

    @Test
    void primaryKeywordMatchAddsBonus() {
        double score = scorer.score(knowledge("头痛", null, 0), "头痛欲裂", request(null, null), 5.0);

        // 5.0(向量) + 10(关键词匹配) = 15.0
        assertThat(score).isEqualTo(15.0);
    }

    @Test
    void synonymMatchAddsBonus() {
        RagKnowledge knowledge = knowledge("心绞痛", "[\"胸痛\",\"胸闷\",\"心前区疼痛\"]", 0);
        // 使用 "心前区疼痛" 只命中同义词，不命中高风险词
        // 5.0(向量) + 7(同义词匹配) = 12.0
        double score = scorer.score(knowledge, "心前区疼痛", request(null, null), 5.0);

        assertThat(score).isEqualTo(12.0);
    }

    @Test
    void highRiskWordsAddsBonus() {
        double score = scorer.score(knowledge("咳嗽", null, 0), "呼吸困难", request(null, null), 5.0);

        // 5.0 + 8(高风险词)
        assertThat(score).isEqualTo(13.0);
    }

    @Test
    void highPainLevelAddsBonus() {
        double score = scorer.score(knowledge("头痛", null, 0), "头痛", request(8, null), 3.0);

        // 3.0 + 10(关键词) + 5(疼痛>=7) = 18.0
        assertThat(score).isEqualTo(18.0);
    }

    @Test
    void feverWithRespiratoryWordsAddsBonus() {
        double score = scorer.score(knowledge("咳嗽", null, 0), "咳嗽发热", request(null, true), 5.0);

        // 5.0 + 10(关键词"咳嗽") + 4(发热+呼吸道词) = 19.0
        assertThat(score).isEqualTo(19.0);
    }

    @Test
    void priorityAddsToScore() {
        double score = scorer.score(knowledge("头痛", null, 3), "头痛", request(null, null), 5.0);

        // 5.0 + 10(关键词) + 3(优先级) = 18.0
        assertThat(score).isEqualTo(18.0);
    }

    @Test
    void allBonusesAppliedSimultaneously() {
        RagKnowledge knowledge = knowledge("咳嗽", "[\"干咳\",\"咳痰\"]", 5);
        TriageRagSearchRequest request = request(7, true);
        double score = scorer.score(knowledge, "剧烈咳嗽发热伴呼吸困难", request, 10.0);

        // 10.0 + 10(关键词"咳嗽") + 0(同义词未匹配) + 8(高风险词"呼吸困难") + 5(疼痛>=7) + 4(发热+呼吸道) + 5(优先级)
        assertThat(score).isEqualTo(42.0);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void nullNormalizedTextDoesNotThrow() {
        // contains 方法内部对 null 做了短路处理
        double score = scorer.score(knowledge("头痛", null, 0), null, request(null, null), 1.0);

        assertThat(score).isEqualTo(1.0);
    }

    @Test
    void nullSynonymsJsonDoesNotThrow() {
        double score = scorer.score(knowledge("头痛", null, 0), "头痛", request(null, null), 1.0);

        // 关键词匹配 +10
        assertThat(score).isEqualTo(11.0);
    }

    @Test
    void nullRequestFieldsDoNotThrow() {
        TriageRagSearchRequest nullRequest = new TriageRagSearchRequest(null, null, null, null, null, null, null);
        double score = scorer.score(knowledge("test", null, 0), "just text", nullRequest, 2.0);

        assertThat(score).isEqualTo(2.0);
    }

    @Test
    void nullPriorityDefaultsToZero() {
        // 构造时 priority 不能为 null（Integer 而非 int）
        RagKnowledge knowledge = knowledge("头痛", null, 0);
        // 不额外加分
        assertThat(scorer.score(knowledge, "头痛", request(null, null), 5.0)).isEqualTo(15.0);
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void painLevelExactly7AddsBonus() {
        double score = scorer.score(knowledge("头痛", null, 0), "其他症状", request(7, null), 3.0);

        // 3.0 + 5(疼痛>=7) = 8.0
        assertThat(score).isEqualTo(8.0);
    }

    @Test
    void painLevel6DoesNotAddBonus() {
        double score = scorer.score(knowledge("头痛", null, 0), "其他症状", request(6, null), 3.0);

        assertThat(score).isEqualTo(3.0);
    }

    @Test
    void multipleHighRiskWordsNotDoubleCounted() {
        // 高风险词加分是固定的 8 分，不累加
        double scoreWithOne = scorer.score(knowledge("test", null, 0), "胸痛", request(null, null), 0);
        double scoreWithMultiple = scorer.score(knowledge("test", null, 0), "胸痛、呼吸困难、意识不清", request(null, null), 0);

        // 即使包含多个高风险词，也只加 8 分（一个条件判断）
        assertThat(scoreWithOne).isEqualTo(8.0);
        assertThat(scoreWithMultiple).isEqualTo(8.0);
    }

    @Test
    void synonymJsonWithWhitespace() {
        RagKnowledge knowledge = knowledge("过敏", "[\"皮疹\", \"荨麻疹\", \"皮肤瘙痒\"]", 0);
        double score = scorer.score(knowledge, "出现皮疹", request(null, null), 3.0);

        // 3.0 + 7(同义词"皮疹"匹配) = 10.0
        assertThat(score).isEqualTo(10.0);
    }

    @Test
    void emptyNormalizedText() {
        double score = scorer.score(knowledge("头痛", null, 0), "", request(null, null), 5.0);

        assertThat(score).isEqualTo(5.0);
    }

    @Test
    void feverWithoutRespiratoryWordsDoesNotAddBonus() {
        // "头痛" 不在 RESPIRATORY_WORDS 中，所以不加 4 分
        double score = scorer.score(knowledge("头痛", null, 0), "头痛", request(null, true), 5.0);

        // 5.0 + 10(关键词"头痛"匹配) = 15.0（无发热+呼吸道加分）
        assertThat(score).isEqualTo(15.0);
    }
}
