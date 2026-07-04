package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖 LLM 响应 JSON 解析逻辑
 * 正常、异常、边界三种场景
 */
class TriageAiResponseParserTest {

    private TriageAiResponseParser parser;

    @BeforeEach
    void setUp() {
        parser = new TriageAiResponseParser(new ObjectMapper());
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 纯 JSON
    // ──────────────────────────────────────────────

    @Test
    void parseValidJson() {
        String json = """
                {
                  "departmentName": "心内科",
                  "riskLevel": "中风险",
                  "reason": "胸闷伴发热，需心内科评估",
                  "suggestions": ["建议心电图检查", "避免剧烈运动"]
                }
                """;

        TriageAiResult result = parser.parse(json, false, "test-model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("心内科");
        assertThat(result.riskLevel()).isEqualTo("中风险");
        assertThat(result.reason()).isEqualTo("胸闷伴发热，需心内科评估");
        assertThat(result.suggestions()).containsExactly("建议心电图检查", "避免剧烈运动");
        assertThat(result.model()).isEqualTo("test-model");
        assertThat(result.modelUsed()).isFalse();
    }

    // ──────────────────────────────────────────────
    // 正常场景 — Markdown fences 包裹的 JSON
    // ──────────────────────────────────────────────

    @Test
    void parseJsonInsideMarkdownFence() {
        String markdownResponse = """
                ```json
                {
                  "departmentName": "呼吸内科",
                  "riskLevel": "高风险",
                  "reason": "呼吸困难伴发热，需紧急处理",
                  "suggestions": ["立即就医", "吸氧"]
                }
                ```
                """;

        TriageAiResult result = parser.parse(markdownResponse, true, "gpt-4");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("呼吸内科");
        assertThat(result.riskLevel()).isEqualTo("高风险");
        assertThat(result.reason()).contains("呼吸困难");
        assertThat(result.suggestions()).hasSize(2);
        assertThat(result.modelUsed()).isTrue();
    }

    @Test
    void parseJsonInsidePlainMarkdownFence() {
        String response = """
                ```
                {"departmentName": "全科", "riskLevel": "低风险", "reason": "症状轻微", "suggestions": []}
                ```
                """;

        TriageAiResult result = parser.parse(response, false, "model-x");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("全科");
    }

    @Test
    void parseJsonWithoutSuggestionsField() {
        String json = """
                {"departmentName": "骨科", "riskLevel": "低风险", "reason": "轻微扭伤"}
                """;

        TriageAiResult result = parser.parse(json, false, "model-y");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("骨科");
        assertThat(result.suggestions()).isEmpty();
    }

    @Test
    void parseJsonWithNullSuggestions() {
        String json = """
                {"departmentName": "骨科", "riskLevel": "低风险", "reason": "轻微扭伤", "suggestions": null}
                """;

        TriageAiResult result = parser.parse(json, false, "model-z");

        assertThat(result.success()).isTrue();
        assertThat(result.suggestions()).isEmpty();
    }

    @Test
    void parseSuccessFromLlmCallResult() {
        LlmCallResult callResult = LlmCallResult.success("test-model", """
                {"departmentName": "皮肤科", "riskLevel": "低风险", "reason": "皮疹", "suggestions": ["外用药物"]}
                """);

        TriageAiResult result = parser.parse(callResult);

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("皮肤科");
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void parseFailureFromLlmCallResult() {
        LlmCallResult callResult = LlmCallResult.failure("test-model", false, "API 调用超时");

        TriageAiResult result = parser.parse(callResult);

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("API 调用超时");
    }

    @Test
    void parseInvalidJsonReturnsError() {
        String invalid = "not json at all";

        TriageAiResult result = parser.parse(invalid, true, "model");

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).startsWith("LLM 响应解析失败");
    }

    @Test
    void parseJsonMissingDepartmentName() {
        String json = """
                {"riskLevel": "低风险", "reason": "轻微症状"}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("缺少必要字段");
    }

    @Test
    void parseJsonMissingRiskLevel() {
        String json = """
                {"departmentName": "全科", "reason": "轻微症状"}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("缺少必要字段");
    }

    @Test
    void parseJsonMissingReason() {
        String json = """
                {"departmentName": "全科", "riskLevel": "低风险"}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("缺少必要字段");
    }

    @Test
    void parseEmptyStringReturnsFailure() {
        TriageAiResult result = parser.parse("", true, "model");

        assertThat(result.success()).isFalse();
    }

    @Test
    void parseNullContentReturnsFailure() {
        // extractJson 返回空字符串 → JSON 解析失败
        TriageAiResult result = parser.parse((String) null, false, "model");

        assertThat(result.success()).isFalse();
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void parseJsonWithExtraFields() {
        String json = """
                {
                  "departmentName": "神经内科",
                  "riskLevel": "中风险",
                  "reason": "头痛持续",
                  "suggestions": ["CT检查"],
                  "extraField": "忽略此字段"
                }
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("神经内科");
    }

    @Test
    void parseJsonWithStringSuggestions() {
        // suggestions 不是数组而是字符串
        String json = """
                {"departmentName": "全科", "riskLevel": "低风险", "reason": "体检", "suggestions": "多喝水"}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.suggestions()).containsExactly("多喝水");
    }

    @Test
    void parseJsonWithEmptySuggestionsArray() {
        String json = """
                {"departmentName": "全科", "riskLevel": "低风险", "reason": "无症状", "suggestions": []}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.suggestions()).isEmpty();
    }

    @Test
    void parseJsonWithNumericRiskLevel() {
        // riskLevel 为数字而非字符串
        String json = """
                {"departmentName": "急诊科", "riskLevel": 3, "reason": "紧急"}
                """;

        TriageAiResult result = parser.parse(json, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.riskLevel()).isEqualTo("3");
    }

    @Test
    void parseTextWithLeadingTextBeforeJson() {
        String response = "根据症状分析，建议如下：\n" +
                "{\"departmentName\":\"消化内科\",\"riskLevel\":\"中风险\",\"reason\":\"腹痛待查\",\"suggestions\":[\"胃镜\"]}";

        TriageAiResult result = parser.parse(response, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("消化内科");
    }

    @Test
    void parseFenceWithLanguageTag() {
        String response = "```json\n{\"departmentName\":\"眼科\",\"riskLevel\":\"低风险\",\"reason\":\"视力下降\"}\n```";

        TriageAiResult result = parser.parse(response, false, "model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("眼科");
    }
}
