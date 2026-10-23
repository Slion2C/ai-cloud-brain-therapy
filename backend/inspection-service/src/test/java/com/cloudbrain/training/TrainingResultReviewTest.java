package com.cloudbrain.training;

import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.common.training.TutorContracts;
import com.cloudbrain.training.StagedContracts.*;
import com.cloudbrain.training.TrainingService.StageEdit;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingResultReviewTest {
    final ResultSynthesisTest f=new ResultSynthesisTest();
    final TrainingAiNoteRepository notes=mock(TrainingAiNoteRepository.class);
    final List<TrainingAiNote> rows=new ArrayList<>();
    final TrainingResultReviewService service=new TrainingResultReviewService(f.f.service,f.tutor,f.f.attempts,f.f.stageRepo,f.f.stageAnswerRepo,notes,f.f.tm);

    @BeforeEach void init() {
        f.init();
        when(notes.findByAttemptIdAndStageNoOrderByIdAsc(40L,3)).thenAnswer(i -> List.copyOf(rows));
        when(notes.save(any())).thenAnswer(i -> { rows.add(i.getArgument(0));return i.getArgument(0); });
        when(f.ai.reviewTrainingResult(any())).thenAnswer(i -> valid(i.getArgument(0)));
    }
    void submitted() {
        f.openResults();
        f.f.service.saveStage(f.f.student,50L,3,f.f.node(new ResultAnswer(List.of(),ResultSynthesisTest.SUMMARY)));
        f.f.service.submitStage(f.f.student,50L,3);
    }
    ReviewResult valid(ReviewRequest request) {
        ReviewSource student=request.sources().stream().filter(s -> s.id().equals("S3")).findFirst().orElseThrow();
        ReviewSource teacher=request.sources().stream().filter(s -> s.id().equals("T1")).findFirst().orElseThrow();
        return new ReviewResult("结合原文复盘，不自动评分。",TutorContracts.REVIEW_AXES.stream().map(code -> new ReviewAxis(code,"DIFFERENCE",
                "学生所写依据摘要","教师已写明的依据","请补充结论与证据的关联。",List.of(new ReviewQuote(student.id(),student.text()),new ReviewQuote(teacher.id(),teacher.text())))).toList(),new ReviewFlow(List.of(),List.of()));
    }

    @Test void submittedReviewUsesOwnWorkLiteralSourcesAndCachesWithoutChangingGradeOrAnswers() {
        submitted();
        var before=f.f.service.stagedDetail(f.f.student,50L);
        assertThat(service.get(f.f.student,50L).review()).isNull();
        var view=service.generate(f.f.student,50L);
        assertThat(view.review().axes()).hasSize(4);
        assertThat(view.assessment()).isEqualTo("UNSCORABLE");
        assertThat(view.sources()).extracting(ReviewSource::id).contains("S1","S3","T1","TNOTE","L0","E0");
        ArgumentCaptor<ReviewRequest> sent=ArgumentCaptor.forClass(ReviewRequest.class);
        verify(f.ai).reviewTrainingResult(sent.capture());
        assertThat(sent.getValue().toString()).contains("12.5","3.5-9.5",ResultSynthesisTest.SUMMARY)
                .doesNotContain("张三丰","13800001234");
        assertThat(service.generate(f.f.student,50L).review()).isEqualTo(view.review());
        verify(f.ai,times(1)).reviewTrainingResult(any());
        var after=f.f.service.stagedDetail(f.f.student,50L);
        assertThat(after.scoreRate()).isEqualTo(before.scoreRate());
        assertThat(after.stages().get(2).answer()).isEqualTo(before.stages().get(2).answer());
        assertThat(rows).hasSize(1);
    }

    @Test void gatesReferenceAnswersUntilOwnResultSubmission() {
        f.openResults();
        assertThatThrownBy(() -> service.get(f.f.student,50L)).hasMessageContaining("提交结果判断后");
        assertThatThrownBy(() -> service.generate(f.f.student,50L)).hasMessageContaining("提交结果判断后");
        assertThatThrownBy(() -> service.get(f.f.teacher,50L)).hasMessageContaining("学生");
        verifyNoInteractions(f.ai);
        assertThat(rows).isEmpty();
    }

    @Test void rejectsFabricatedQuotesAndKeepsOriginalsAvailableWhenAiFails() {
        submitted();
        doAnswer(i -> {
            ReviewResult result=valid(i.getArgument(0));
            ReviewAxis first=result.axes().get(0);
            List<ReviewAxis> axes=new ArrayList<>(result.axes());
            axes.set(0,new ReviewAxis(first.code(),first.status(),first.studentSummary(),first.teacherSummary(),first.feedback(),List.of(new ReviewQuote("S3","编造的CT阴性结果"))));
            return new ReviewResult(result.overview(),axes);
        }).when(f.ai).reviewTrainingResult(any());
        assertThatThrownBy(() -> service.generate(f.f.student,50L)).hasMessageContaining("暂不可用");
        assertThat(rows).isEmpty();
        assertThat(service.get(f.f.student,50L).sources()).isNotEmpty();
    }

    @Test void sourceChangesInvalidateTheCachedAssessment() {
        submitted();
        service.generate(f.f.student,50L);
        TrainingCaseStage st=f.f.stageRows.stream().filter(s -> s.getStageNo()==1).findFirst().orElseThrow();
        st.edit(st.getContentJson(),f.f.service.encode(new ConsultKey("肺炎待证实","补充教师判断依据")));
        assertThat(service.get(f.f.student,50L).review()).isNull();
        service.generate(f.f.student,50L);
        verify(f.ai,times(2)).reviewTrainingResult(any());
    }

    @Test void rejectsInventedFlowAndDoesNotCacheOrChangeStudentWork() {
        submitted();
        var before=f.f.service.stagedDetail(f.f.student,50L);
        doAnswer(i -> {
            ReviewResult result=valid(i.getArgument(0));
            return new ReviewResult(result.overview(),result.axes(),new ReviewFlow(List.of(
                    new ReviewFlowNode("s1","STUDENT","EVIDENCE","S3","编造的CT阴性结果")),List.of()));
        }).when(f.ai).reviewTrainingResult(any());
        assertThatThrownBy(() -> service.generate(f.f.student,50L)).hasMessageContaining("暂不可用");
        assertThat(rows).isEmpty();
        var after=f.f.service.stagedDetail(f.f.student,50L);
        assertThat(after.scoreRate()).isEqualTo(before.scoreRate());
        assertThat(after.stages().get(2).answer()).isEqualTo(before.stages().get(2).answer());
    }

    @Test void teacherNarrativeIsSavedPreservedByOldEditorsAndHiddenBeforeSubmit() throws Exception {
        f.f.create();
        f.f.service.updateStage(f.f.teacher,50L,3,new StageEdit(null,f.f.node(Map.of("labs",List.of(new LabKey(0,"HIGH",null),new LabKey(1,"NORMAL",null)),
                "summary","肺炎待证实","rationale","证据：咳嗽；解读：需影像；鉴别：肺栓塞；下一步：核对胸部CT"))));
        f.f.publish(); // legacy lab-key save must retain the teacher's prose
        var key=f.f.json.readTree(f.f.stageRows.stream().filter(s -> s.getStageNo()==3).findFirst().orElseThrow().getKeyJson());
        assertThat(key.get("summary").asText()).isEqualTo("肺炎待证实");
        assertThat(key.get("rationale").asText()).contains("肺栓塞");
        assertThat(f.f.service.startStaged(f.f.student,50L).stages().get(2).key()).isNull();
    }
}
