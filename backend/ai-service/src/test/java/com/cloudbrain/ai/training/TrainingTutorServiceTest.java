package com.cloudbrain.ai.training;

import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingTutorServiceTest {
    final ObjectMapper json=new ObjectMapper();
    final ExamModelClient model=mock(ExamModelClient.class);
    final AiCallLogService callLog=mock(AiCallLogService.class);
    final TrainingTutorService service=new TrainingTutorService(model,callLog,new AiRagProperties(),json);
    final MatchRequest match=new MatchRequest("发热3天",List.of(new MatchQuestion("q1","问诊","咳嗽吗"),new MatchQuestion("q2","查体","听诊肺部")),"你咳不咳嗽？");
    final ExplainRequest explain=new ExplainRequest("STAGED","发热","1 问诊","主诉：发热3天",
            List.of(new Item("Q:q1","漏问关键问题","咳嗽吗 → 咳黄痰")),"关注呼吸道症状");

    void returns(Object out){ when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(out)); }

    @Test void matchKeepsOnlyPresetIdsAndMarksInputUntrusted(){
        returns(Map.of("id","q1"));
        assertThat(service.match(match).id()).isEqualTo("q1");
        ArgumentCaptor<String> user=ArgumentCaptor.forClass(String.class);
        verify(model).text(contains("不可信数据"),user.capture());
        assertThat(user.getValue()).contains("你咳不咳嗽","不可信数据");
        reset(model); returns(Map.of("id","q9"));
        assertThat(service.match(match).id()).isNull();
        reset(model); when(model.text(anyString(),anyString())).thenReturn(json.createObjectNode().putNull("id"));
        assertThat(service.match(match).id()).isNull();
        reset(model); returns(Map.of("diagnosis","肺炎"));
        assertThatThrownBy(()->service.match(match)).isInstanceOf(BusinessException.class).hasMessage(TrainingTutorService.INVALID);
    }
    @Test void explainRejectsUnknownRefsAndOverlongText(){
        returns(Map.of("overview","漏问了咳嗽","items",List.of(Map.of("ref","Q:q1","text","应问呼吸道症状")),"takeaways",List.of("发热先问定位症状","")));
        ExplainResult r=service.explain(explain);
        assertThat(r.items()).extracting(ItemNote::ref).containsExactly("Q:q1");
        assertThat(r.takeaways()).containsExactly("发热先问定位症状");
        for(Object bad:List.of(
                Map.of("overview","x","items",List.of(Map.of("ref","Q:q9","text","y")),"takeaways",List.of()),
                Map.of("overview","长".repeat(301),"items",List.of(),"takeaways",List.of()),
                Map.of("overview","x","items",List.of(Map.of("ref","Q:q1","text","长".repeat(301))),"takeaways",List.of()),
                Map.of("overview","x","items",List.of(),"takeaways",List.of("1","2","3","4")),
                Map.of("overview","","items",List.of(),"takeaways",List.of()))){
            reset(model); returns(bad);
            assertThatThrownBy(()->service.explain(explain)).isInstanceOf(BusinessException.class).hasMessage(TrainingTutorService.INVALID);
        }
    }
    @Test void explanationsAddressTheStudentDirectly(){
        assertThat(TrainingTutorService.EXPLAIN_PROMPT).contains("用“你”称呼");
        assertThat(TrainingTutorService.FOLLOW_UP_PROMPT).contains("用“你”称呼");
    }
    @Test void followUpAndReportAreLengthChecked(){
        returns(Map.of("answer","本题未提供胸片结果"));
        assertThat(service.followUp(new FollowUpRequest(explain,"讲解",List.of(),"胸片怎样？")).answer()).isEqualTo("本题未提供胸片结果");
        reset(model); returns(Map.of("answer","长".repeat(601)));
        assertThatThrownBy(()->service.followUp(new FollowUpRequest(explain,"讲解",List.of(),"q"))).isInstanceOf(BusinessException.class);
        reset(model); returns(Map.of("summary","整体不错","weaknesses",List.of(Map.of("title","漏问","text","关键问题漏问较多")),"suggestions",List.of("多练发热")));
        assertThat(service.report(new ReportRequest("{\"solved\":3}")).weaknesses()).hasSize(1);
        reset(model); returns(Map.of("summary","x","weaknesses",List.of(1,2,3,4,5),"suggestions",List.of()));
        assertThatThrownBy(()->service.report(new ReportRequest("{}"))).isInstanceOf(BusinessException.class);
    }
    @Test void emptyInputIsRejectedWithoutCallingModelAndLogHasNoContent(){
        assertThatThrownBy(()->service.explain(new ExplainRequest("STAGED","x","1","",List.of(),null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->service.match(new MatchRequest("x",List.of(),"hi"))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(model);
        returns(Map.of("id","q2"));
        service.match(match);
        ArgumentCaptor<String> req=ArgumentCaptor.forClass(String.class);
        verify(callLog).log(eq("TRAINING_MATCH"),any(),anyBoolean(),anyBoolean(),anyBoolean(),req.capture(),any(),any(),anyLong());
        assertThat(req.getValue()).doesNotContain("咳嗽").startsWith("inputChars=");
    }
    @Test void explainUsesTeachingDocumentsAndReturnsThemAsReferences(){
        var search=mock(com.cloudbrain.ai.rag.service.RagDocumentSearchService.class);
        var grounded=new TrainingTutorService(model,callLog,new AiRagProperties(),json,search);
        when(search.search(eq("TEACHING"),anyString(),eq(3))).thenReturn(List.of(new com.cloudbrain.ai.rag.dto.RagDocumentHit(
                1L,9L,"TEACHING","发热问诊要点","发热患者先问伴随症状","诊断学讲义","2026版","GUIDELINE",0.5,false,null)));
        returns(Map.of("overview","漏问了咳嗽","items",List.of(Map.of("ref","Q:q1","text","应问呼吸道症状")),"takeaways",List.of()));
        ExplainResult r=grounded.explain(explain);
        assertThat(r.references()).containsExactly(new Reference("发热问诊要点","诊断学讲义","2026版","UNREVIEWED"));
        ArgumentCaptor<String> user=ArgumentCaptor.forClass(String.class);
        verify(model).text(anyString(),user.capture());
        assertThat(user.getValue()).contains("教学参考资料","发热患者先问伴随症状");
        // Without documents the explanation still works and cites nothing.
        reset(model); when(search.search(anyString(),anyString(),anyInt())).thenReturn(List.of());
        returns(Map.of("overview","漏问了咳嗽","items",List.of(),"takeaways",List.of()));
        assertThat(grounded.explain(explain).references()).isEmpty();
    }
}
