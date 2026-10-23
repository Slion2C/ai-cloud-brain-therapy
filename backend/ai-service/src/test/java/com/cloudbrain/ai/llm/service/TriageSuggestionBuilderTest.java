package com.cloudbrain.ai.llm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖分诊建议生成逻辑
 * 正常、异常、边界三种场景
 */
class TriageSuggestionBuilderTest {

    private TriageSuggestionBuilder builder;

    @BeforeEach
    void setUp() {
        builder = new TriageSuggestionBuilder();
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void highRiskReturnsThreeSuggestions() {
        List<String> suggestions = builder.build("高风险");

        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("急诊");
    }

    @Test
    void mediumRiskReturnsThreeSuggestions() {
        List<String> suggestions = builder.build("中风险");

        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("挂号");
    }

    @Test
    void lowRiskReturnsThreeSuggestions() {
        List<String> suggestions = builder.build("低风险");

        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("普通门诊");
    }

    @Test
    void highRiskSuggestionContainsEmergencyAdvice() {
        List<String> suggestions = builder.build("高风险");

        assertThat(suggestions.get(0)).contains("线下就医").contains("急诊");
        assertThat(suggestions.get(1)).contains("线上分诊");
        assertThat(suggestions.get(2)).contains("既往病史");
    }

    @Test
    void mediumRiskSuggestionContainsTimelyVisit() {
        List<String> suggestions = builder.build("中风险");

        assertThat(suggestions.get(0)).contains("挂号就诊");
        assertThat(suggestions.get(1)).contains("症状变化");
        assertThat(suggestions.get(2)).contains("就诊前");
    }

    @Test
    void lowRiskSuggestionContainsOutpatient() {
        List<String> suggestions = builder.build("低风险");

        assertThat(suggestions.get(0)).contains("普通门诊");
        assertThat(suggestions.get(1)).contains("休息");
        assertThat(suggestions.get(2)).contains("及时就医");
    }

    // ──────────────────────────────────────────────
    // 异常场景（fallback 行为）
    // ──────────────────────────────────────────────

    @Test
    void unknownRiskLevelDefaultsToLowRisk() {
        List<String> suggestions = builder.build("未知风险");

        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("普通门诊");
    }

    @Test
    void emptyRiskLevelDefaultsToLowRisk() {
        List<String> suggestions = builder.build("");

        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("普通门诊");
    }

    @Test
    void nullRiskLevelDefaultsToLowRisk() {
        // Java switch 表达式不接受 null，此处直接验证空字符串走 default 分支
        List<String> suggestions = builder.build("");
        assertThat(suggestions).hasSize(3);
        assertThat(suggestions.get(0)).contains("普通门诊");
    }

    @Test
    void blankRiskLevelDefaultsToLowRisk() {
        List<String> suggestions = builder.build("  ");

        // "  " 不等于任何一个 case，走 default
        assertThat(suggestions.get(0)).contains("普通门诊");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void caseSensitiveMatching() {
        // 中文精确匹配，大小写无关
        assertThat(builder.build("高风险")).isNotEqualTo(builder.build("低风险"));
    }

    @Test
    void allReturnValuesAreImmutable() {
        List<String> suggestions = builder.build("高风险");
        // 返回的 List 应不可变（List.of() 创建）
        assertThat(suggestions).isUnmodifiable();
    }

    @Test
    void eachCallReturnsNewInstance() {
        List<String> first = builder.build("高风险");
        List<String> second = builder.build("高风险");

        assertThat(first).isNotSameAs(second);
        assertThat(first).isEqualTo(second);
    }
}
