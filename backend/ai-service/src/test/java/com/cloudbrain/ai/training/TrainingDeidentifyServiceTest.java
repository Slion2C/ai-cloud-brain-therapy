package com.cloudbrain.ai.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.TrainingDeidentifyContracts;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TrainingDeidentifyServiceTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void acceptsBooleanModelUsedAndBoundedReviewPromptArray() {
        JsonNode output = output(true, List.of("  请核对检查时间线和异常值  "));

        var result = TrainingDeidentifyService.validate(output);

        assertThat(result.modelUsed()).isTrue();
        assertThat(result.reviewPrompts()).containsExactly("请核对检查时间线和异常值");
    }

    @Test
    void retainsArrayReviewPromptsAndTrimsEachPrompt() {
        JsonNode output = output(true, List.of("  核对隐私  ", "核对医学事实"));

        var result = TrainingDeidentifyService.validate(output);

        assertThat(result.reviewPrompts()).containsExactly("核对隐私", "核对医学事实");
    }

    @Test
    void rejectsUnsafeModelUsedCoercionsAndInvalidPromptShapes() {
        for (Object modelUsed : java.util.Arrays.asList(false, "true", "false", "TRUE", 1, "yes", null)) {
            assertThatThrownBy(() -> TrainingDeidentifyService.validate(output(modelUsed, List.of("核对"))))
                    .isInstanceOf(BusinessException.class);
        }
        for (Object prompts : List.of("核对", " ", List.of(), List.of(" "),
                List.of("x".repeat(201)), List.of("核对", Map.of("text", "对象")), 1)) {
            assertThatThrownBy(() -> TrainingDeidentifyService.validate(output(true, prompts)))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    void rejectsTextualArraysForProseFieldsInsteadOfJoiningModelOutput() {
        ObjectNode textualArrayReports = (ObjectNode) output(true, List.of("核对"));
        textualArrayReports.set("reports", json.valueToTree(List.of("检查摘要一", "检查摘要二")));
        assertThatThrownBy(() -> TrainingDeidentifyService.validate(textualArrayReports))
                .isInstanceOf(BusinessException.class);

        ObjectNode objectReports = (ObjectNode) output(true, List.of("核对"));
        objectReports.set("reports", json.valueToTree(List.of(Map.of("name", "检查"))));
        assertThatThrownBy(() -> TrainingDeidentifyService.validate(objectReports))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void retriesOnceWithSchemaRepairAfterControlledInvalidShape() {
        ExamModelClient model = mock(ExamModelClient.class);
        TrainingDeidentifyService service = new TrainingDeidentifyService(model, new AiRagProperties(), json);
        ObjectNode invalid = (ObjectNode) output(true, List.of("核对"));
        invalid.set("reports", json.valueToTree(List.of(Map.of("name", "检查"))));
        when(model.text(anyString(), anyString())).thenReturn(invalid, output(true, List.of("核对")));

        var result = service.deidentify(new TrainingDeidentifyContracts.Request(
                "标题", "分诊", "问诊", List.of("检查"), List.of("检验"), "报告", "快照"));

        assertThat(result.reports()).isEqualTo("检查检验结果摘要");
        verify(model, times(2)).text(anyString(), anyString());
    }

    private JsonNode output(Object modelUsed, Object prompts) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("sanitizedTitle", "教学病例");
        value.put("triageSummary", "推荐科室：消化内科；风险等级：低风险；仅供参考");
        value.put("consultation", "已完成问诊并确认病历摘要");
        value.put("sceneNotes", "用于教学复核");
        value.put("reports", "检查检验结果摘要");
        value.put("reviewPrompts", prompts);
        value.put("modelUsed", modelUsed);
        return json.valueToTree(value);
    }
}
