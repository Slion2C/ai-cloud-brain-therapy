package com.cloudbrain.training;

import com.cloudbrain.common.training.LearningContracts.*;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.training.StagedContracts.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingLearningServiceTest {
    final TrainingResultReviewTest f=new TrainingResultReviewTest();
    final TrainingReasoningRepository records=mock(TrainingReasoningRepository.class);
    final TrainingLearningRevisionRepository revisions=mock(TrainingLearningRevisionRepository.class);
    final Map<Integer,TrainingReasoningRecord> documents=new HashMap<>();
    final List<TrainingLearningRevision> versions=new ArrayList<>();
    final TrainingLearningService service=new TrainingLearningService(f.f.f.service,f.f.tutor,f.service,f.f.f.attempts,
            f.f.f.stageRepo,f.f.f.stageAnswerRepo,records,revisions,f.f.f.tm,true,"14B","72B");
    final String token=UUID.randomUUID().toString();
    @BeforeEach void init() {
        f.init();
        ReflectionTestUtils.setField(f.f.f.service,"learning",service);
        when(records.findByAttemptIdAndStageNo(eq(40L),anyInt())).thenAnswer(i -> Optional.ofNullable(documents.get(i.<Integer>getArgument(1))));
        when(records.save(any())).thenAnswer(i -> { TrainingReasoningRecord row=i.getArgument(0);documents.put(row.stageNo,row);return row; });
        when(revisions.findByAttemptIdOrderByIdAsc(40L)).thenAnswer(i -> List.copyOf(versions));
        when(revisions.findByAttemptIdAndDraftToken(eq(40L),anyString())).thenAnswer(i -> versions.stream().filter(r -> r.draftToken.equals(i.getArgument(1))).findFirst());
        when(revisions.findByIdAndAttemptId(anyLong(),eq(40L))).thenAnswer(i -> versions.stream().filter(r -> r.id.equals(i.getArgument(0))).findFirst());
        when(revisions.save(any())).thenAnswer(i -> { TrainingLearningRevision row=i.getArgument(0);if(row.id==null) { row.id=100L+versions.size();versions.add(row); }return row; });
    }
    void open() {
        f.f.openResults();
        f.f.f.service.saveStage(f.f.f.student,50L,3,f.f.f.node(new ResultAnswer(List.of(),ResultSynthesisTest.SUMMARY)));
    }
    ReasoningDocument document() {
        return new ReasoningDocument(List.of(new EvidenceLink("肺炎",new ReviewQuote("S3","单凭血常规不能确诊肺炎"),new ReviewQuote("L0","白细胞 12.5"),"UNCERTAIN")),List.of());
    }
    TrainingLearningService.RevisionInput input(String summary) { return new TrainingLearningService.RevisionInput(token,summary,"补充检验特异性不足及缺失影像的限制。"); }
    @Test void preSubmissionSourcesExcludeAllTeacherKeysAndLockedStages() {
        f.f.realCase();
        var view=service.get(f.f.f.student,50L,1,null);
        assertThat(view.sources()).extracting(ReviewSource::kind).doesNotContain("TEACHER");
        assertThat(view.sources()).extracting(ReviewSource::id).doesNotContain("L0","E0","S3","T1");
        assertThatThrownBy(() -> service.get(f.f.f.student,50L,3,null)).hasMessageContaining("上一阶段");
        assertThatThrownBy(() -> service.list(f.f.f.student,50L)).hasMessageContaining("上一阶段");
    }
    @Test void confirmationFreezesWithSubmissionAndNeverChangesTheOriginalAnswer() {
        open();
        var view=service.get(f.f.f.student,50L,3,null);
        assertThat(service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true)).confirmed()).isTrue();
        f.f.f.service.submitStage(f.f.f.student,50L,3);
        assertThat(service.get(f.f.f.student,50L,3,null).frozen()).isTrue();
        assertThatThrownBy(() -> service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true))).hasMessageContaining("已提交");
        assertThat(f.f.f.service.stagedDetail(f.f.f.student,50L).stages().get(2).answer().get("summary").asText()).isEqualTo(ResultSynthesisTest.SUMMARY);
    }
    @Test void changedTextInvalidatesConfirmationAndRejectsAnOldHash() {
        open();var view=service.get(f.f.f.student,50L,3,null);
        service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true));
        f.f.f.service.saveStage(f.f.f.student,50L,3,f.f.f.node(new ResultAnswer(List.of(),ResultSynthesisTest.SUMMARY+"还需复查。")));
        var changed=service.get(f.f.f.student,50L,3,null);
        assertThat(changed.stale()).isTrue();assertThat(changed.confirmed()).isFalse();
        assertThatThrownBy(() -> service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true))).hasMessageContaining("已变化");
        f.f.f.service.submitStage(f.f.f.student,50L,3);
        assertThat(documents.get(3).frozenAt).isNull();
    }
    @Test void fabricatedCrossCaseTeacherAndWrongKindReferencesAreRejected() {
        open();var view=service.get(f.f.f.student,50L,3,null);
        for(ReviewQuote bad:List.of(new ReviewQuote("OTHER_CASE","白细胞 12.5"),new ReviewQuote("T1","肺炎"),new ReviewQuote("L0","CT已排除出血"),new ReviewQuote("S1","肺炎"))) {
            var badDoc=new ReasoningDocument(List.of(new EvidenceLink("肺炎",document().links().get(0).statement(),bad,"SUPPORTS")),List.of());
            assertThatThrownBy(() -> service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),badDoc,true))).hasMessageContaining("引用");
        }
        assertThat(documents).isEmpty();
    }
    @Test void modelGenerationUsesOwnVisibleDraftAndCachesWithoutConfirming() {
        open();when(f.f.ai.organizeTraining(any())).thenReturn(document());
        var result=service.generate(f.f.f.student,50L,3,null);
        assertThat(result.confirmed()).isFalse();
        assertThat(result.document()).isEqualTo(document());
        assertThat(service.generate(f.f.f.student,50L,3,null).document()).isEqualTo(document());
        verify(f.f.ai,times(1)).organizeTraining(argThat(r -> r.sources().stream().noneMatch(s -> s.kind().equals("TEACHER"))));
    }
    @Test void changedDraftWhileModelRunsCannotBeApplied() {
        open();when(f.f.ai.organizeTraining(any())).thenAnswer(i -> {
            f.f.f.service.saveStage(f.f.f.student,50L,3,f.f.f.node(new ResultAnswer(List.of(),ResultSynthesisTest.SUMMARY+"补充信息。")));return document();
        });
        assertThatThrownBy(() -> service.generate(f.f.f.student,50L,3,null)).hasMessageContaining("生成期间");
        assertThat(documents).isEmpty();
    }
    @Test void unavailableAiDoesNotBlockManualOrganizationOrSubmission() {
        open();when(f.f.ai.organizeTraining(any())).thenThrow(new IllegalStateException("timeout"));
        assertThatThrownBy(() -> service.generate(f.f.f.student,50L,3,null)).hasMessageContaining("手动");
        var view=service.get(f.f.f.student,50L,3,null);
        service.save(f.f.f.student,50L,3,null,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true));
        f.f.f.service.submitStage(f.f.f.student,50L,3);
        assertThat(f.f.f.attempt.submitted()).isTrue();
    }
    @Test void revisionsRoundTripAreIdempotentAndLeaveOriginalScoresAndAnswersIntact() {
        f.submitted();var before=f.f.f.service.stagedDetail(f.f.f.student,50L);
        var draft=service.saveDraft(f.f.f.student,50L,input(ResultSynthesisTest.SUMMARY+"补充复查。"));
        assertThat(draft.submittedAt()).isNull();
        assertThat(service.list(f.f.f.student,50L).revisions()).hasSize(1);
        var submitted=service.submitRevision(f.f.f.student,50L,input(draft.summary()));
        assertThat(service.submitRevision(f.f.f.student,50L,input(draft.summary())).id()).isEqualTo(submitted.id());
        assertThat(submitted.version()).isEqualTo(1);assertThat(versions).hasSize(1);
        assertThatThrownBy(() -> service.saveDraft(f.f.f.student,50L,input("不能改已提交版本"))).hasMessageContaining("已提交");
        var after=f.f.f.service.stagedDetail(f.f.f.student,50L);
        assertThat(after.scoreRate()).isEqualTo(before.scoreRate());assertThat(after.submittedAt()).isEqualTo(before.submittedAt());
        assertThat(after.stages()).isEqualTo(before.stages());
        var next=service.submitRevision(f.f.f.student,50L,new TrainingLearningService.RevisionInput(UUID.randomUUID().toString(),draft.summary(),"再次补充"));
        assertThat(next.version()).isEqualTo(2);
    }
    @Test void revisionRequiresSummaryAndReasonAndOnlyOneOpenDraft() {
        f.submitted();
        assertThatThrownBy(() -> service.submitRevision(f.f.f.student,50L,new TrainingLearningService.RevisionInput(token,"太短",""))).hasMessageContaining("至少20");
        assertThatThrownBy(() -> service.saveDraft(f.f.f.student,50L,new TrainingLearningService.RevisionInput(UUID.randomUUID().toString(),ResultSynthesisTest.SUMMARY,""))).hasMessageContaining("已有");
        assertThat(service.list(f.f.f.student,50L).revisions()).hasSize(1);
    }
    @Test void revisionReasoningUsesRevisionTextAndFreezesAfterRevisionSubmission() {
        f.submitted();service.saveDraft(f.f.f.student,50L,input(ResultSynthesisTest.SUMMARY));
        var view=service.get(f.f.f.student,50L,3,token);
        service.save(f.f.f.student,50L,3,token,new TrainingLearningService.SaveReasoning(view.sourceHash(),document(),true));
        service.submitRevision(f.f.f.student,50L,input(ResultSynthesisTest.SUMMARY));
        assertThat(service.get(f.f.f.student,50L,3,token).frozen()).isTrue();
        assertThat(service.get(f.f.f.student,50L,3,token).confirmed()).isTrue();
        assertThatThrownBy(() -> service.generate(f.f.f.student,50L,3,token)).hasMessageContaining("已提交");
    }
    @Test void revisionReviewUsesSameTeacherReferenceForBothVersionsCachesAndInvalidatesOnTeacherEdits() {
        f.submitted();var row=service.submitRevision(f.f.f.student,50L,input(ResultSynthesisTest.SUMMARY+"需结合后续病程。"));
        var reviewed=service.reviewRevision(f.f.f.student,50L,row.id());
        assertThat(reviewed.review().original().sources().stream().filter(s -> !s.kind().equals("STUDENT")).toList())
                .isEqualTo(reviewed.review().revised().sources().stream().filter(s -> !s.kind().equals("STUDENT")).toList());
        assertThat(service.reviewRevision(f.f.f.student,50L,row.id()).review()).isEqualTo(reviewed.review());
        verify(f.f.ai,times(2)).reviewTrainingResult(any());
        var teacher=f.f.f.stageRows.get(0);teacher.edit(teacher.getContentJson(),f.f.f.service.encode(new ConsultKey("肺炎待证实","新教师说明")));
        assertThat(service.list(f.f.f.student,50L).revisions().get(0).review()).isNull();
    }
    @Test void rejectsOtherStudentsTeachersDisabledFlagAndRevisionIds() {
        f.submitted();
        assertThatThrownBy(() -> service.get(f.f.f.teacher,50L,3,null)).hasMessageContaining("学生");
        var other=TrainingServiceTest.account(6L,"student");
        assertThatThrownBy(() -> service.get(other,50L,3,null)).hasMessageContaining("开始作答");
        assertThatThrownBy(() -> service.reviewRevision(f.f.f.student,50L,999L)).hasMessageContaining("不存在");
        var disabled=new TrainingLearningService(f.f.f.service,f.f.tutor,f.service,f.f.f.attempts,f.f.f.stageRepo,f.f.f.stageAnswerRepo,records,revisions,f.f.f.tm,false,"14B","72B");
        assertThat(disabled.capability(f.f.f.student,50L).enabled()).isFalse();
        assertThatThrownBy(() -> disabled.get(f.f.f.student,50L,3,null)).hasMessageContaining("尚未开放");
    }
}
