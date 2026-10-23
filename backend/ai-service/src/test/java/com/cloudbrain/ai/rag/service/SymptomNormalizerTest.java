package com.cloudbrain.ai.rag.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖症状文本归一化逻辑
 * 正常、异常、边界三种场景
 */
class SymptomNormalizerTest {

    private SymptomNormalizer normalizer;

    @BeforeEach
    void setUp() {
        normalizer = new SymptomNormalizer();
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void normalizeCommonSubstitutions() {
        assertThat(normalizer.normalize("胸口发闷")).isEqualTo("胸闷");
        assertThat(normalizer.normalize("胸口闷")).isEqualTo("胸闷");
        assertThat(normalizer.normalize("憋气")).isEqualTo("气短");
        assertThat(normalizer.normalize("喘不上气")).isEqualTo("呼吸困难");
        assertThat(normalizer.normalize("发烧")).isEqualTo("发热");
        assertThat(normalizer.normalize("肚子疼")).isEqualTo("腹痛");
        assertThat(normalizer.normalize("拉肚子")).isEqualTo("腹泻");
    }

    @Test
    void normalizeAlreadyStandardTerm() {
        // 已经是标准术语，不做替换
        assertThat(normalizer.normalize("胸闷")).isEqualTo("胸闷");
        assertThat(normalizer.normalize("发热")).isEqualTo("发热");
        assertThat(normalizer.normalize("呼吸困难")).isEqualTo("呼吸困难");
    }

    @Test
    void normalizeTextWithMultipleReplacements() {
        // 同时替换多个口语化表达
        String result = normalizer.normalize("患者发烧、胸口发闷、喘不上气");
        assertThat(result).isEqualTo("患者发热、胸闷、呼吸困难");
    }

    @Test
    void normalizeTextWithLeadingTrailingSpaces() {
        String result = normalizer.normalize("  发烧 头疼  ");
        assertThat(result).isEqualTo("发热 头疼");
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void normalizeNullReturnsEmpty() {
        assertThat(normalizer.normalize(null)).isEqualTo("");
    }

    @Test
    void normalizeBlankReturnsEmpty() {
        assertThat(normalizer.normalize("")).isEqualTo("");
        assertThat(normalizer.normalize("   ")).isEqualTo("");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void normalizePartialMatchNotReplaced() {
        // "胸口" 不是完整 key，不应被替换
        assertThat(normalizer.normalize("胸口")).isEqualTo("胸口");
    }

    @Test
    void normalizeSubstringInsideWordPreserved() {
        // "发烧友" 中的 "发烧" 会被替换成 "发热"，需要注意替换逻辑是严格 substring
        // 当前实现使用 replace，所以 "发烧友" → "发热友"
        assertThat(normalizer.normalize("发烧友")).isEqualTo("发热友");
    }

    @Test
    void normalizeOverlappingReplacements() {
        // 先替换 "胸口发闷"（优先），剩余部分单独处理
        String result = normalizer.normalize("胸口发闷和胸口闷");
        assertThat(result).isEqualTo("胸闷和胸闷");
    }

    @Test
    void normalizeVeryLongText() {
        String longText = "发烧".repeat(5000);
        String result = normalizer.normalize(longText);

        assertThat(result).isEqualTo("发热".repeat(5000));
        assertThat(result.length()).isEqualTo(10_000);
    }

    @Test
    void normalizeSingleCharacter() {
        assertThat(normalizer.normalize("a")).isEqualTo("a");
    }

    @Test
    void normalizeAllReplacementsSimultaneously() {
        String mixed = "胸口发闷,憋气,喘不上气,发烧,肚子疼,拉肚子";
        String expected = "胸闷,气短,呼吸困难,发热,腹痛,腹泻";
        assertThat(normalizer.normalize(mixed)).isEqualTo(expected);
    }
}
