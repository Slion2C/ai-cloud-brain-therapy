package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.ExamProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamAiServiceTest {
    final ExamModelClient model=mock(ExamModelClient.class);
    final ExamRagService rag=mock(ExamRagService.class);
    final ObjectMapper json=new ObjectMapper();
    final ExamAiService service=new ExamAiService(model,rag,json);
    Finding finding(String origin){return new Finding("lung","NOT_EVALUABLE","limited", "",origin,List.of("8:3"),"missing images");}
    AnalysisRequest input(ExamProfile p,String purpose){return new AnalysisRequest(p.name(),"context","selected pages",List.of(new ImageInput(new Source("8:3",8L,3,purpose,"unknown",""),"data:image/png;base64,aGVsbG8=","PDF page 3")));}
    @ParameterizedTest @EnumSource(ExamProfile.class)
    void passesActualImageContentForEveryProfile(ExamProfile p) {
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new AnalysisResult(List.of(finding("MODEL_OBSERVATION")),List.of(),List.of())));
        AnalysisResult result = service.analyze(input(p,"ORIGINAL_IMAGE"));
        assertThat(result.findings()).hasSize(1);
        assertThat(result.claims()).hasSize(1);
        assertThat(result.claims().get(0).sourceId()).startsWith("exam-source-").doesNotContain("8:3");
        // Legacy clients do not provide a source revision. The claim remains
        // traceable but must stay REVIEW_REQUIRED until the caller supplies one.
        assertThat(result.claims().get(0).sourceVersion()).isNull();
        assertThat(result.claims().get(0).reviewStatus()).isEqualTo("PENDING_REVIEW");
        verify(model).vision(contains(p.recognitionPrompt()),argThat(content -> content.stream().anyMatch(part ->
                "image_url".equals(part.get("type")) && ((Map<?,?>)part.get("image_url")).get("url").toString().startsWith("data:image/png;base64,"))));
        verifyNoInteractions(rag);
    }
    @Test void reportsCannotMasqueradeAsIndependentImageObservation() {
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new AnalysisResult(List.of(finding("MODEL_OBSERVATION")),List.of(),List.of())));
        assertThatThrownBy(() -> service.analyze(input(ExamProfile.HEAD_CT,"EXISTING_REPORT"))).isInstanceOf(BusinessException.class);
    }
    @Test void countsOneFindingOnceWithMultipleSourceEdges() {
        Finding fromTwoPages = new Finding("lung", "NOT_EVALUABLE", "limited", "",
                "MODEL_OBSERVATION", List.of("8:3", "8:4"), "missing images");
        when(model.vision(anyString(), anyList())).thenReturn(json.valueToTree(
                new AnalysisResult(List.of(fromTwoPages), List.of(), List.of())));
        List<ImageInput> pages = List.of(
                new ImageInput(new Source("8:3", 8L, 3, "ORIGINAL_IMAGE", "unknown", "", "v1"), "data:image/png;base64,aGVsbG8=", "page 3"),
                new ImageInput(new Source("8:4", 8L, 4, "ORIGINAL_IMAGE", "unknown", "", "v1"), "data:image/png;base64,aGVsbG8=", "page 4"));

        AnalysisResult result = service.analyze(new AnalysisRequest("CHEST_CT", "context", "selected pages", pages));

        assertThat(result.claims()).hasSize(2);
        assertThat(result.claims()).extracting(c -> c.claimId()).containsOnly(result.claims().get(0).claimId());
        assertThat(result.evidenceSummary().claimCount()).isEqualTo(1);
        assertThat(result.claims()).extracting(c -> c.sourceId()).doesNotHaveDuplicates();
    }
    @Test void rejectsUnknownSourceReferences() {
        Finding bad=new Finding("brain","ABNORMAL","finding","","MODEL_OBSERVATION",List.of("999:1"),"");
        when(model.vision(anyString(),anyList())).thenReturn(json.valueToTree(new AnalysisResult(List.of(bad),List.of(),List.of())));
        assertThatThrownBy(() -> service.analyze(input(ExamProfile.HEAD_CT,"ORIGINAL_IMAGE"))).isInstanceOf(BusinessException.class);
    }
    ReportRequest reportInput(){return new ReportRequest("CHEST_CT","context","one slice",List.of(finding("DOCTOR")),List.of("limited"));}
    @Test void noMatchOrganizesFactsWithoutInventingKnowledgeOrAdvice() {
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new ExamRagService.Context(List.of(),"outline","NO_MATCH"));
        ReportResult r=service.report(reportInput());
        assertThat(r.citations()).isEmpty(); assertThat(r.recommendations()).isEmpty(); assertThat(r.findings()).contains("limited");
        verifyNoInteractions(model);
    }
    @Test void unavailableRagKeepsManualFacts() {
        when(rag.retrieve(any(),anyString(),anyList())).thenThrow(new IllegalStateException());
        assertThat(service.report(reportInput()).ragStatus()).isEqualTo("UNAVAILABLE");
    }
    @Test void rejectsFabricatedCitations() throws Exception {
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new ExamRagService.Context(List.of(new Citation(3L,"norm","https://source","v1","quote")),"outline","KEYWORD_ONLY"));
        when(model.text(anyString(),anyString())).thenReturn(json.readTree("{\"impression\":\"limited\",\"recommendations\":\"\",\"citationIds\":[999]}"));
        assertThatThrownBy(() -> service.report(reportInput())).isInstanceOf(BusinessException.class).hasMessageContaining("引用");
        verify(model,times(2)).text(anyString(),anyString());
        verify(rag).retrieve(any(),anyString(),anyList());
    }
    void knowledge() {
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new ExamRagService.Context(
                List.of(new Citation(3L,"retrieved guideline","https://source","v1","actual retrieved excerpt")),"outline","HYBRID"));
    }
    @ParameterizedTest
    @ValueSource(strings = {"[3]", "[\"3\"]", "[\" 3 \",3,\"003\"]"})
    void normalizesOnlyMatchingNumericIdsAndKeepsActualSource(String ids) throws Exception {
        knowledge();
        when(model.text(anyString(),anyString())).thenReturn(json.readTree(
                "{\"impression\":\"limited\",\"recommendations\":\"\",\"citationIds\":"+ids+"}"));
        ReportResult result=service.report(reportInput());
        assertThat(result.citations()).containsExactly(new Citation(3L,"retrieved guideline","https://source","v1","actual retrieved excerpt"));
        verify(model).text(contains("本次允许使用的 citationIds 数字：[3]"),anyString());
    }
    @Test void regeneratesOnceWithSameKnowledgeAndUsesOnlyCorrectedReport() throws Exception {
        knowledge();
        when(model.text(anyString(),anyString())).thenReturn(
                json.readTree("{\"impression\":\"incorrect draft\",\"recommendations\":\"\",\"citationIds\":[1]}"),
                json.readTree("{\"impression\":\"corrected draft\",\"recommendations\":\"\",\"citationIds\":[3]}"));
        ReportResult result=service.report(reportInput());
        assertThat(result.impression()).isEqualTo("corrected draft");
        assertThat(result.citations()).extracting(Citation::chunkId).containsExactly(3L);
        verify(model).text(contains("上一轮引用编号校验失败"),contains("actual retrieved excerpt"));
        verify(model,times(2)).text(anyString(),anyString());
        verify(rag).retrieve(any(),anyString(),anyList());
    }
    @ParameterizedTest
    @ValueSource(strings = {"[3,999]", "[\"999\"]", "[3.0]", "[true]", "[null]", "[{}]", "[\"chunk-3\"]", "[\"3.0\"]", "[\"3e0\"]", "[18446744073709551619]", "[\"9223372036854775808\"]"})
    void neverSilentlyDropsOrCoercesInvalidCitations(String ids) throws Exception {
        knowledge();
        when(model.text(anyString(),anyString())).thenReturn(json.readTree(
                "{\"impression\":\"limited\",\"recommendations\":\"\",\"citationIds\":"+ids+"}"));
        assertThatThrownBy(() -> service.report(reportInput())).isInstanceOf(BusinessException.class)
                .hasMessageContaining("草稿未保存").hasMessageContaining("已确认所见保留");
        verify(model,times(2)).text(anyString(),anyString());
    }
    @Test void emptyCitationsCannotSupportRecommendations() throws Exception {
        knowledge();
        when(model.text(anyString(),anyString())).thenReturn(json.readTree(
                "{\"impression\":\"limited\",\"recommendations\":\"unsupported advice\",\"citationIds\":[]}"));
        ReportResult result=service.report(reportInput());
        assertThat(result.citations()).isEmpty();
        assertThat(result.recommendations()).isEmpty();
        verify(model).text(anyString(),anyString());
    }

    @Test void unreviewedKnowledgeCannotProduceReadyEvidenceGate() throws Exception {
        when(rag.retrieve(any(),anyString(),anyList())).thenReturn(new ExamRagService.Context(
                List.of(new Citation(3L, "unreviewed", "https://source", "v1", "quote", "GUIDELINE",
                        null, null, null, null, "UNREVIEWED")), "outline", "KEYWORD_ONLY"));
        when(model.text(anyString(),anyString())).thenReturn(json.readTree(
                "{\"impression\":\"limited\",\"recommendations\":\"\",\"citationIds\":[3]}"));

        ReportResult result = service.report(reportInput());

        assertThat(result.evidenceSummary().gate()).isEqualTo("REVIEW_REQUIRED");
        assertThat(result.evidenceSummary().reasonCodes()).contains("SOURCE_NOT_MEDICALLY_REVIEWED");
        assertThat(result.evidenceSummary().validSourceCount()).isZero();
    }
    @Test void countsOneReportImpressionOnceWithMultipleCitations() throws Exception {
        when(rag.retrieve(any(), anyString(), anyList())).thenReturn(new ExamRagService.Context(
                List.of(new Citation(3L, "guideline one", "https://one", "v1", "quote one"),
                        new Citation(4L, "guideline two", "https://two", "v1", "quote two")), "outline", "HYBRID"));
        when(model.text(anyString(), anyString())).thenReturn(json.readTree(
                "{\"impression\":\"limited\",\"recommendations\":\"\",\"citationIds\":[3,4]}"));

        ReportResult result = service.report(reportInput());

        assertThat(result.claims()).hasSize(2);
        assertThat(result.claims()).extracting(c -> c.claimId()).containsOnly(result.claims().get(0).claimId());
        assertThat(result.evidenceSummary().claimCount()).isEqualTo(1);
    }
    @Test void malformedCorrectionStillCannotProduceReport() throws Exception {
        knowledge();
        when(model.text(anyString(),anyString())).thenReturn(
                json.readTree("{\"impression\":\"invalid citation\",\"recommendations\":\"\",\"citationIds\":[999]}"),
                json.readTree("{\"impression\":\"missing required fields\"}"));
        assertThatThrownBy(() -> service.report(reportInput())).isInstanceOf(BusinessException.class).hasMessageContaining("结构无效");
        verify(model,times(2)).text(anyString(),anyString());
    }
}
