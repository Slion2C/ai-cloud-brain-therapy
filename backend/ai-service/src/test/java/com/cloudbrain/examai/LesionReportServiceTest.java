package com.cloudbrain.examai;

import com.cloudbrain.common.examai.LesionContracts.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LesionReportServiceTest {
    ObjectMapper json=new ObjectMapper();ExamModelClient model=mock(ExamModelClient.class);
    LesionReportService service=new LesionReportService(mock(ExamAiService.class),model,json);
    @Test void inventedCaseIdsAreRejected()throws Exception{
        assertThatThrownBy(()->LesionReportService.validateIds(json.readTree("{\"observation\":\"相似\",\"evidenceIds\":[\"invented\"]}"),Set.of("e1"),"observation")).hasMessageContaining("未检索");
    }
    @Test void noCasesDoesNotCallModel(){
        assertThat(service.compare(new Comparison("L1","suspected",null,null,List.of())).citations()).isEmpty();verifyNoInteractions(model);
    }
    @Test void multimodalComparisonHasActualPatientAndHistoricalPixels()throws Exception{
        String image="data:image/png;base64,AQ==";
        when(model.vision(anyString(),anyList())).thenReturn(json.readTree("{\"observation\":\"局部形态相似，不能据此确诊\",\"evidenceIds\":[\"e1\"]}"));
        var result=service.compare(new Comparison("L1","suspected",image,image,List.of(new CaseEvidence("e1","case1","n1","RADIOLOGIST_RATING","https://source","v1","评分，不是病理",image))));
        assertThat(result.citations()).hasSize(1);assertThat(result.citations().get(0).docType()).isEqualTo("CASE");assertThat(result.citations().get(0).chunkId()).isNull();
        verify(model).vision(anyString(),argThat(content->content.stream().filter(c->"image_url".equals(c.get("type"))).count()==3));
        verify(model,never()).text(anyString(),anyString());
    }
}
