package com.cloudbrain.ai.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.TrainingDraftContracts;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TrainingDraftServiceTest {
    final ObjectMapper json = new ObjectMapper();
    final ExamModelClient model = mock(ExamModelClient.class);
    final AiCallLogService logs = mock(AiCallLogService.class);
    final AiRagProperties config = new AiRagProperties();
    final TrainingDraftService service = new TrainingDraftService(model, logs, config, json);
    final TrainingDraftContracts.Request request = new TrainingDraftContracts.Request("STAGED", "CHEST_CT", "教学病例", "{\"stages\":[]}");

    @Test void validDraftIsReturnedAndOnlySummaryIsLogged() {
        when(model.text(anyString(), anyString())).thenReturn(json.valueToTree(Map.of(
                "suggestedTitle", "咳嗽伴发热", "scenario", "咳嗽两周", "impression", "社区获得性肺炎", "note", "核对",
                "questions", List.of(
                        Map.of("id", "q1", "category", "问诊", "prompt", "发热多久？", "answer", "三天", "key", true, "after", List.of()),
                        Map.of("id", "q2", "category", "查体", "prompt", "肺部听诊", "answer", "右下肺湿啰音", "key", true, "after", List.of("q1")),
                        Map.of("id", "q3", "category", "问诊", "prompt", "痰的颜色？", "answer", "黄痰", "key", false, "after", List.of("q2"))),
                "difficulty", 3, "difficultyReasons", List.of("需要主动问诊"),
                "reviewChecklist", List.of("核对隐私", "核对医学准确性"), "modelUsed", true)));
        var result = service.draft(request);
        assertThat(result.questions()).hasSize(3);
        assertThat(result.questions().get(1).after()).containsExactly("q1");
        verify(logs).log(eq("TRAINING_DRAFT"), anyString(), eq(true), eq(false), eq(false), contains("inputChars="), eq("ok"), isNull(), anyLong());
    }

    @Test void invalidQuestionReferenceIsRejected() {
        when(model.text(anyString(), anyString())).thenReturn(json.valueToTree(Map.of(
                "suggestedTitle", "题目", "impression", "判断", "questions", List.of(
                        Map.of("id", "q1", "category", "问诊", "prompt", "问题一", "answer", "回答一", "after", List.of("q9")),
                        Map.of("id", "q2", "category", "问诊", "prompt", "问题二", "answer", "回答二", "after", List.of()),
                        Map.of("id", "q3", "category", "问诊", "prompt", "问题三", "answer", "回答三", "after", List.of())),
                "difficulty", 3, "difficultyReasons", List.of(), "reviewChecklist", List.of(), "modelUsed", true)));
        assertThatThrownBy(() -> service.draft(request)).isInstanceOf(BusinessException.class);
    }

    @Test void modelUsedFalseIsRejected() {
        when(model.text(anyString(), anyString())).thenReturn(json.valueToTree(Map.of("modelUsed", false)));
        assertThatThrownBy(() -> service.draft(request)).isInstanceOf(BusinessException.class);
    }
}
