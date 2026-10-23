package com.cloudbrain.ai.training;

import com.cloudbrain.common.training.LearningContracts.*;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingReasoningTest {
    final ObjectMapper json=new ObjectMapper();
    final ExamModelClient model=mock(ExamModelClient.class);
    final TrainingTutorService service=new TrainingTutorService(model,mock(AiCallLogService.class),new AiRagProperties(),json);
    final ReasoningRequest request=new ReasoningRequest(1,List.of(new ReviewSource("S1","STUDENT","判断","白细胞异常支持感染可能"),new ReviewSource("L0","CASE","结果","白细胞12.5")));
    @Test void smallModelOnlyOrganizesExplicitQuotedRelationships() {
        var document=new ReasoningDocument(List.of(new EvidenceLink("感染",new ReviewQuote("S1","白细胞异常支持感染可能"),new ReviewQuote("L0","白细胞12.5"),"SUPPORTS")),List.of());
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(document));
        assertThat(service.organize(request)).isEqualTo(document);
        verify(model).text(contains("不评价正确性"),anyString(),eq("Qwen/Qwen2.5-14B-Instruct"),anyString());
        verify(model,never()).text(anyString(),anyString());
    }
    @Test void emptyRelationshipsAreValidAndFabricatedEvidenceIsDiscarded() {
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReasoningDocument(List.of(),List.of())));
        assertThat(service.organize(request).links()).isEmpty();
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReasoningDocument(List.of(new EvidenceLink("感染",new ReviewQuote("S1","感染可能"),new ReviewQuote("L0","CT阴性"),"SUPPORTS")),List.of())));
        assertThat(service.organize(request).links()).isEmpty();
    }
    @Test void paraphrasedItemsDoNotHideOtherGroundedRelationships() {
        var valid=new EvidenceLink("感染",new ReviewQuote("S1","白细胞异常支持感染可能"),new ReviewQuote("L0","白细胞12.5"),"SUPPORTS");
        var paraphrased=new EvidenceLink("感染",valid.statement(),new ReviewQuote("L0","白细胞增高"),"SUPPORTS");
        var inventedDiagnosis=new EvidenceLink("肺炎",valid.statement(),valid.evidence(),"SUPPORTS");
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReasoningDocument(List.of(paraphrased,valid,inventedDiagnosis),List.of())));
        assertThat(service.organize(request).links()).containsExactly(valid);
    }
    @Test void teacherSourcesAndOversizedRequestsAreRejectedBeforeModelCall() {
        assertThatThrownBy(() -> service.organize(new ReasoningRequest(1,List.of(new ReviewSource("T1","TEACHER","答案","感染"))))).hasMessageContaining("无效");
        verifyNoInteractions(model);
    }
}
