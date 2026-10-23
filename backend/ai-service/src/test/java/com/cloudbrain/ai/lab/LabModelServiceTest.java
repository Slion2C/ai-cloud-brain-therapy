package com.cloudbrain.ai.lab;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Citation;
import com.cloudbrain.common.examai.ExamAiContracts.ImageInput;
import com.cloudbrain.common.examai.ExamAiContracts.Source;
import com.cloudbrain.common.lab.*;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static com.cloudbrain.common.lab.LabContracts.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LabModelServiceTest {
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final ExamModelClient model=mock(ExamModelClient.class);
    final LabRagService rag=mock(LabRagService.class);
    final LabModelService service=new LabModelService(model,rag,json);
    final Data facts=new Data(new Sampling(null,"","blood","UNKNOWN","",true),List.of(new Metric("r","WBC","WBC","NUMERIC","5","10^9/L","","","","","DOCTOR",List.of(),true,"")),"","","");
    ReportRequest request(){return new ReportRequest("CBC",facts,"");}
    Report output(List<Long> ids){return new Report("summary","interpretation","recommendation","limitations",ids,null,null);}
    @Test void onlyActualCitationsAreAccepted(){
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new LabRagService.Context(List.of(),"","NO_MATCH"));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(output(List.of(999L))));
        assertThatThrownBy(()->service.report(request())).isInstanceOf(BusinessException.class).hasMessageContaining("引用");
    }
    @Test void noHitAndUnavailableStillOrganizeFactsWithoutAdvice(){
        when(rag.retrieve(any(),anyString(),anyList())).thenThrow(new IllegalStateException("unavailable"));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(output(List.of())));
        var r=service.report(request());assertThat(r.retrievalStatus()).isEqualTo("UNAVAILABLE");assertThat(r.recommendations()).isEmpty();assertThat(r.citations()).isEmpty();
        assertThat(r.evidenceSummary().gate()).isEqualTo("REVIEW_REQUIRED");
    }
    @Test void workflowPoliciesCannotSupportMedicalRecommendations(){
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new LabRagService.Context(List.of(new Citation(1L,"Policy","repo:workflow","v1","original","WORKFLOW_POLICY")),"","KEYWORD_ONLY"));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(output(List.of(1L))));
        var report=service.report(request());
        assertThat(report.recommendations()).isEmpty();
        assertThat(report.evidenceSummary().gate()).isEqualTo("REVIEW_REQUIRED");
    }
    @Test void insufficientEvidenceMayHaveEmptyInterpretationWithoutInventingNormality(){
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new LabRagService.Context(List.of(),"","NO_MATCH"));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(new Report("WBC 5.13", "", "", "Reference range not supplied",List.of(),null,null)));
        var report=service.report(request());assertThat(report.interpretation()).isEmpty();assertThat(report.limitations()).contains("not supplied");
    }
    @Test void genuineImageContentIsSentAndModelReviewFlagIsReset(){
        var metric=new Metric("r","WBC","WBC","NUMERIC","<0.1","10^9/L","","","","","REPORT",List.of("7:2"),true,"");
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new Analysis(List.of(metric),List.of(),"","","")));
        var result=service.analyze(new com.cloudbrain.common.lab.LabContracts.AnalysisRequest("CBC","synthetic",List.of(new ImageInput(new Source("7:2",7L,2,"EXISTING_REPORT","",""),"data:image/png;base64,AAAA",""))));
        ArgumentCaptor<List> content=ArgumentCaptor.forClass(List.class);verify(model).vision(anyString(),content.capture());
        assertThat(content.getValue().toString()).contains("image_url","data:image/png;base64,AAAA","7:2");
        assertThat(result.metrics().get(0).reviewed()).isFalse();assertThat(result.metrics().get(0).rawValue()).isEqualTo("<0.1");verifyNoInteractions(rag);
    }
    @Test void comparisonRejectsFabricatedSources(){
        var m=facts.metrics().get(0);var d=new Difference("WBC","WBC",m,m,"0","COMPARABLE","limitation","1:r","2:r");
        assertThatThrownBy(()->LabModelService.validateComparison(new Comparison(List.of(new Change("WBC","same","limited","999:r","2:r"))),List.of(d))).isInstanceOf(BusinessException.class);
    }
}
