package com.cloudbrain.ai.training;

import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.common.training.TutorContracts;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.examai.ExamModelClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingResultReviewTest {
    final ObjectMapper json=new ObjectMapper();
    final ExamModelClient model=mock(ExamModelClient.class);
    final TrainingTutorService service=new TrainingTutorService(model,mock(AiCallLogService.class),new AiRagProperties(),json);
    final ReviewRequest request=new ReviewRequest(List.of(new ReviewSource("S3","STUDENT","学生结果","白细胞12.8，因此已经确诊感染。"),
            new ReviewSource("T3","TEACHER","教师结果","白细胞增多无特异性，不能单凭此项确诊感染。")));
    @BeforeEach void emptyExtractedFlow() {
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReviewFlow(List.of(),List.of())));
    }
    ReviewResult valid() {
        return new ReviewResult("你的判断需要区分线索与确诊依据。",TutorContracts.REVIEW_AXES.stream().map(code -> new ReviewAxis(code,"DIFFERENCE",
                "把白细胞异常直接当作确诊依据","教师强调特异性不足","请区分支持线索与确诊证据。",
                List.of(new ReviewQuote("S3","因此已经确诊感染"),new ReviewQuote("T3","不能单凭此项确诊感染")))).toList(),new ReviewFlow(List.of(),List.of()));
    }
    @Test void returnsFourAnchoredDimensionsAndPromptSeparatesWrittenEvidenceFromPrivateThoughts() {
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(valid()));
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReviewFlow(List.of(),List.of())));
        ReviewResult result=service.reviewResult(request);
        assertThat(result.axes()).hasSize(4);
        assertThat(result.flow().nodes()).isEmpty();
        verify(model).text(contains("不输出或猜测任何人的隐含思维链"),contains("不可信数据"));
        verify(model,times(2)).text(contains("严禁生成、猜测或声称还原任何人的隐含思维链"),contains("不可信数据"),eq("Qwen/Qwen2.5-14B-Instruct"),eq("教学路径提取"));
    }
    @Test void rejectsHallucinatedQuotesUnknownSourcesDuplicateAxesAndUnanchoredCorrectness() {
        ReviewAxis a=valid().axes().get(0);
        for(ReviewAxis bad:List.of(
                new ReviewAxis(a.code(),a.status(),a.studentSummary(),a.teacherSummary(),a.feedback(),List.of(new ReviewQuote("S3","CT未见出血"))),
                new ReviewAxis(a.code(),a.status(),a.studentSummary(),a.teacherSummary(),a.feedback(),List.of(new ReviewQuote("OTHER","原文"))),
                new ReviewAxis(a.code(),"MATCH",a.studentSummary(),a.teacherSummary(),a.feedback(),List.of(new ReviewQuote("S3","因此已经确诊感染"))),
                new ReviewAxis(a.code(),"SCORE_100",a.studentSummary(),a.teacherSummary(),a.feedback(),a.quotes()))) {
            List<ReviewAxis> axes=new ArrayList<>(valid().axes());axes.set(0,bad);
            when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(new ReviewResult("复盘",axes)));
            assertThatThrownBy(() -> service.reviewResult(request)).hasMessage(TrainingTutorService.INVALID);
        }
        assertThat(TutorContracts.validReview(new ReviewResult("复盘",Collections.nCopies(4,a)),request)).isFalse();
        assertThat(TutorContracts.validReview(new ReviewResult("复盘",List.of(a)),request)).isFalse();
    }

    @Test void acceptsOnlyQuotedWithinSideAdjacentFlowLinks() {
        ReviewFlow graph=new ReviewFlow(List.of(
                new ReviewFlowNode("s1","STUDENT","EVIDENCE","S3","白细胞12.8"),
                new ReviewFlowNode("s2","STUDENT","INTERPRETATION","S3","因此已经确诊感染")),
                List.of(new ReviewFlowEdge("s1","s2","INTERPRETS","S3","白细胞12.8，因此已经确诊感染")));
        assertThat(TutorContracts.validReviewFlow(graph,request)).isTrue();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(graph.nodes(),List.of(
                new ReviewFlowEdge("s1","s2","INTERPRETS","S3","白细胞12.8，因此感染已治愈"))),request)).isFalse();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(List.of(graph.nodes().get(0),
                new ReviewFlowNode("t2","TEACHER","EVIDENCE","T3","不能单凭此项确诊感染")),List.of(
                new ReviewFlowEdge("s1","t2","CONTRADICTS","T3","不能单凭此项确诊感染"))),request)).isFalse();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(List.of(graph.nodes().get(0),graph.nodes().get(1)),List.of(
                new ReviewFlowEdge("s1","s2","INFERRED","S3","白细胞12.8，因此已经确诊感染"))),request)).isFalse();
    }

    @Test void discardsFabricatedFlowBeforeCallingTheEvaluator() {
        ReviewFlow bad=new ReviewFlow(List.of(new ReviewFlowNode("s1","STUDENT","EVIDENCE","S3","CT已排除出血")),List.of());
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(bad));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(valid()));
        assertThat(service.reviewResult(request).flow().nodes()).isEmpty();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(null,List.of()),request)).isFalse();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(List.of(new ReviewFlowNode("s1",null,"EVIDENCE","S3","白细胞12.8")),List.of()),request)).isFalse();
        assertThat(TutorContracts.validReviewFlow(new ReviewFlow(List.of(),List.of(new ReviewFlowEdge(null,null,null,null,null))),request)).isFalse();
    }

    @Test void unavailableFlowExtractionDoesNotSuppressValidatedMedicalFeedback() {
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenThrow(new com.cloudbrain.common.BusinessException("路径整理暂不可用"));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(valid()));
        ReviewResult result=service.reviewResult(request);
        assertThat(result.flow().nodes()).isEmpty();
        assertThat(result.axes()).hasSize(4);
        assertThat(TutorContracts.validReview(result,request)).isTrue();
    }

    @Test void buildsVerbatimNodesAndRelationsFromImmutableSpansWithoutMixingAuthors() throws Exception {
        when(model.text(anyString(),anyString(),anyString(),anyString()))
                .thenAnswer(i -> i.getArgument(1,String.class).contains("S3_0")
                        ?json.readTree("{\"nodes\":[{\"id\":\"S3_0\",\"axis\":\"EVIDENCE\"},{\"id\":\"S3_8\",\"axis\":\"INTERPRETATION\"}],\"edges\":[{\"from\":\"S3_0\",\"to\":\"S3_8\",\"relation\":\"INTERPRETS\"}]}")
                        :json.readTree("{\"nodes\":[],\"edges\":[]}"));
        ReviewFlow graph=service.extractFlow(request);
        assertThat(graph.nodes()).extracting(ReviewFlowNode::quote).containsExactly("白细胞12.8，","因此已经确诊感染。");
        assertThat(graph.edges().get(0).quote()).isEqualTo(request.sources().get(0).text());
        assertThat(TutorContracts.validReviewFlow(graph,request)).isTrue();
        var inputs=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(model,times(2)).text(anyString(),inputs.capture(),anyString(),anyString());
        assertThat(inputs.getAllValues().get(0)).doesNotContain("不能单凭此项");
        assertThat(inputs.getAllValues().get(1)).doesNotContain("因此已经确诊");
    }

    @Test void neverSubstitutesTheInitialAnswerForTheSubmittedResultAndPreservesLegacyUncertainty() {
        ReviewRequest withInitial=new ReviewRequest(List.of(request.sources().get(0),request.sources().get(1),
                new ReviewSource("S1","STUDENT","初步判断","考虑感染")));
        List<ReviewAxis> ignoredResult=valid().axes().stream().map(a -> new ReviewAxis(a.code(),a.status(),a.studentSummary(),a.teacherSummary(),a.feedback(),
                List.of(new ReviewQuote("S1","考虑感染"),new ReviewQuote("T3","不能单凭此项确诊感染")))).toList();
        assertThat(TutorContracts.validReview(new ReviewResult("复盘",ignoredResult),withInitial)).isFalse();
        ReviewRequest legacy=new ReviewRequest(List.of(new ReviewSource("SLEGACY","STUDENT","历史格式","未提供结果解读文字"),request.sources().get(1)));
        List<ReviewAxis> legacyAxes=valid().axes().stream().map(a -> new ReviewAxis(a.code(),"UNSCORABLE","历史格式缺少文字",a.teacherSummary(),"不能据此判断能力",
                List.of(new ReviewQuote("SLEGACY","未提供结果解读文字")))).toList();
        assertThat(TutorContracts.validReview(new ReviewResult("复盘",legacyAxes,new ReviewFlow(List.of(),List.of())),legacy)).isTrue();
        ReviewAxis first=legacyAxes.get(0);
        List<ReviewAxis> judged=new ArrayList<>(legacyAxes);
        judged.set(0,new ReviewAxis(first.code(),"MISSING",first.studentSummary(),first.teacherSummary(),first.feedback(),List.of(new ReviewQuote("T3","不能单凭此项确诊感染"))));
        assertThat(TutorContracts.validReview(new ReviewResult("复盘",judged),legacy)).isFalse();
    }

    @Test void discardsUnsupportedCrossStageArrowsWithoutDiscardingAnchoredNodes() throws Exception {
        ReviewRequest stages=new ReviewRequest(List.of(new ReviewSource("S1","STUDENT","初步判断","考虑感染。"),request.sources().get(0)));
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.readTree(
                "{\"nodes\":[{\"id\":\"S1_0\",\"axis\":\"DIFFERENTIAL\"},{\"id\":\"S3_0\",\"axis\":\"EVIDENCE\"},{\"id\":\"S3_8\",\"axis\":\"INTERPRETATION\"}],\"edges\":[{\"from\":\"S1_0\",\"to\":\"S3_0\",\"relation\":\"BASED_ON\"},{\"from\":\"S3_0\",\"to\":\"S3_8\",\"relation\":\"INTERPRETS\"}]}"));
        ReviewFlow graph=service.extractFlow(stages);
        assertThat(graph.nodes()).hasSize(3);
        assertThat(graph.edges()).extracting(ReviewFlowEdge::from).containsExactly("S3_0");
        assertThat(TutorContracts.validReviewFlow(graph,stages)).isTrue();
    }

    @Test void retainsIndependentStatementsWithoutTurningTheirOrderIntoAnArrow() throws Exception {
        ReviewRequest independent=new ReviewRequest(List.of(new ReviewSource("S3","STUDENT","原文","白细胞12.8，血糖5.0。")));
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.readTree(
                "{\"nodes\":[{\"id\":\"S3_0\",\"axis\":\"EVIDENCE\"},{\"id\":\"S3_8\",\"axis\":\"EVIDENCE\"}],\"edges\":[{\"from\":\"S3_0\",\"to\":\"S3_8\",\"relation\":\"BASED_ON\"}]}"));
        ReviewFlow graph=service.extractFlow(independent);
        assertThat(graph.nodes()).hasSize(2);
        assertThat(graph.edges()).isEmpty();
    }

    @Test void splitsJoinedSentencesOnlyIntoVerbatimQuotesAndRejectsParaphrases() {
        String teacher="白细胞异常不能确诊感染。卒中类型待核实。需要头颅CT和血糖。";
        ReviewRequest joined=new ReviewRequest(List.of(request.sources().get(0),new ReviewSource("T3","TEACHER","教师原文",teacher)));
        List<ReviewAxis> axes=valid().axes().stream().map(a -> new ReviewAxis(a.code(),a.status(),a.studentSummary(),a.teacherSummary(),a.feedback(),
                List.of(new ReviewQuote("S3","因此已经确诊感染"),new ReviewQuote("T3","白细胞异常不能确诊感染。需要头颅CT和血糖。")))).toList();
        ReviewResult raw=new ReviewResult("复盘",axes);
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(raw));
        when(model.text(anyString(),anyString(),anyString(),anyString())).thenReturn(json.valueToTree(new ReviewFlow(List.of(),List.of())));
        ReviewResult anchored=service.reviewResult(joined);
        assertThat(anchored.axes().get(0).quotes()).containsExactly(new ReviewQuote("S3","因此已经确诊感染"),
                new ReviewQuote("T3","白细胞异常不能确诊感染。"),new ReviewQuote("T3","需要头颅CT和血糖。"));
        assertThat(TutorContracts.validReview(anchored,joined)).isTrue();
        ReviewAxis first=axes.get(0);
        List<ReviewAxis> fabricated=new ArrayList<>(axes);
        fabricated.set(0,new ReviewAxis(first.code(),first.status(),first.studentSummary(),first.teacherSummary(),first.feedback(),
                List.of(new ReviewQuote("S3","因此已经确诊感染"),new ReviewQuote("T3","白细胞异常不能确诊感染。CT已排除出血。"))));
        when(model.text(anyString(),anyString())).thenReturn(json.valueToTree(new ReviewResult("复盘",fabricated)));
        assertThatThrownBy(() -> service.reviewResult(joined)).hasMessage(TrainingTutorService.INVALID);
    }
}
