package com.cloudbrain.ai.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.DifficultyContracts.Request;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrainingDifficultyServiceTest {
    final ObjectMapper json=new ObjectMapper();
    final ExamModelClient model=mock(ExamModelClient.class);
    final TrainingDifficultyService service=new TrainingDifficultyService(model);
    final Request request=new Request("STAGED","乏力","{\"keyQuestions\":3}");

    @Test void validRatingIsReturnedAndInputIsMarkedUntrusted(){
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(Map.of("stars",4,"reasons",List.of(" 关键线索在月经史 ",""))));
        var r=service.rate(request);
        assertThat(r.stars()).isEqualTo(4);assertThat(r.reasons()).containsExactly("关键线索在月经史");
        ArgumentCaptor<String> content=ArgumentCaptor.forClass(String.class);verify(model).text(contains("不可信数据"),content.capture());
        assertThat(content.getValue()).contains("keyQuestions","不可信数据");
    }
    @Test void outOfRangeOrMalformedOutputIsRejected(){
        for(Object bad:List.of(Map.of("stars",6,"reasons",List.of()),Map.of("stars",0,"reasons",List.of()),Map.of("stars","4","reasons",List.of()),
                Map.of("stars",3),Map.of("stars",3,"reasons",List.of("1","2","3","4","5","6")),Map.of("stars",3,"reasons",List.of("长".repeat(101))),Map.of("stars",3.5,"reasons",List.of()))){
            reset(model);when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(bad));
            assertThatThrownBy(()->service.rate(request)).isInstanceOf(BusinessException.class).hasMessage(TrainingDifficultyService.INVALID);
        }
    }
    @Test void emptyFeaturesAreRejectedWithoutCallingModel(){
        assertThatThrownBy(()->service.rate(new Request("SINGLE","x"," "))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(model);
    }
}
