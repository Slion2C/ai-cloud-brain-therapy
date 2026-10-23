package com.cloudbrain.training;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.training.StagedContracts.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ResultSynthesisTest {
    final StagedTrainingTest f=new StagedTrainingTest();
    final AiInternalClient ai=mock(AiInternalClient.class);
    final TrainingTutorService tutor=new TrainingTutorService(f.service,f.attempts,f.answers,f.events,f.cases,f.stageRepo,f.stageAnswerRepo,
            mock(TrainingAiNoteRepository.class),mock(TrainingAiReportRepository.class),ai,f.json,f.tm);
    static final String SUMMARY="白细胞12.5×10^9/L，需结合咳嗽和肺部查体评估感染可能；单凭血常规不能确诊肺炎，需核对影像证据。";

    @BeforeEach void init() { f.init(); }

    void realCase() {
        f.publishable();
        ReflectionTestUtils.setField(f.saved,"provenanceType","AUTHORIZED_DEIDENTIFIED");
        f.service.startStaged(f.student,50L);
    }
    void openResults() {
        realCase();
        f.service.saveStage(f.student,50L,1,f.node(new ConsultAnswer("首要诊断：肺炎\n鉴别诊断：肺栓塞\n下一步：核对影像与血常规")));
        f.service.submitStage(f.student,50L,1);
        f.service.saveStage(f.student,50L,2,f.node(new OrderAnswer(List.of(new OrderPick("EXAM:3",null)))));
        f.service.submitStage(f.student,50L,2);
    }

    @Test void narrativeDraftRoundTripsAndSubmitsWithoutRangeOrFindingJudgments() {
        openResults();
        assertThatThrownBy(() -> f.service.submitStage(f.student,50L,3)).hasMessageContaining("至少 20");
        f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(),"太短")));
        assertThatThrownBy(() -> f.service.submitStage(f.student,50L,3)).hasMessageContaining("至少 20");
        assertThatThrownBy(() -> f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(),"字".repeat(3001)))))
                .hasMessageContaining("3000");
        f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(new LabJudge(0,"HIGH")),"  "+SUMMARY+"\n需要复核。  ")));
        var draft=f.service.stagedDetail(f.student,50L).stages().get(2);
        assertThat(draft.answer().get("summary").asText()).isEqualTo(SUMMARY+"\n需要复核。");
        assertThat(draft.answer().get("labs")).hasSize(1);
        assertThat(draft.key()).isNull();
        var done=f.service.submitStage(f.student,50L,3);
        assertThat(done.attemptStatus()).isEqualTo("SUBMITTED");
        assertThat(done.stages().get(2).score().get("assessment").asText()).isEqualTo("UNSCORABLE");
        // Required orders hit 1/2. A prose answer contributes no fabricated clinical grade.
        assertThat(done.scoreRate()).isEqualTo(0.5);
        assertThat(f.findingAnswers).isEmpty();
        assertThatThrownBy(() -> f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(),SUMMARY))))
                .hasMessageContaining("已提交");
    }

    @Test void generationUsesVisibleValuesAndEarlierJudgmentWithoutHiddenResultKeysOrSaving() {
        openResults();
        var result=f.stageRows.stream().filter(r -> r.getStageNo()==3).findFirst().orElseThrow();
        ReflectionTestUtils.setField(result,"keyJson",f.service.encode(new ResultKey(List.of(new LabKey(0,"HIGH","HIDDEN_RESULT_KEY")),List.of())));
        when(ai.followUpTraining(any())).thenReturn(new FollowUpResult(SUMMARY));
        assertThat(tutor.synthesizeResult(f.student,50L).summary()).isEqualTo(SUMMARY);
        ArgumentCaptor<FollowUpRequest> sent=ArgumentCaptor.forClass(FollowUpRequest.class);
        verify(ai).followUpTraining(sent.capture());
        assertThat(sent.getValue().context().context()).contains("12.5","10^9/L","3.5-9.5","咳嗽","肺栓塞","社区获得性肺炎")
                .doesNotContain("HIDDEN_RESULT_KEY","张三丰","13800001234");
        assertThat(sent.getValue().question()).contains("不得补造","鉴别诊断");
        assertThat(f.service.stagedDetail(f.student,50L).stages().get(2).answer()).isNull();
        assertThat(f.attempt.getCurrentStage()).isEqualTo(3);
        assertThat(f.savedEvents).filteredOn(e -> TrainingService.AI_CALL.equals(e.getEventType())).singleElement()
                .satisfies(e -> assertThat(e.getPayloadJson()).contains("RESULT_SYNTHESIS","\"ok\":true"));
    }

    @Test void generationRequiresOwnOpenRealCaseStageAndDoesNotUnlockAnything() {
        realCase();
        assertThatThrownBy(() -> tutor.synthesizeResult(f.teacher,50L)).hasMessageContaining("学生");
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("上一阶段");
        ReflectionTestUtils.setField(f.saved,"provenanceType","FICTIONAL");
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("不支持");
        verifyNoInteractions(ai);
    }

    @Test void generationChecksAiConsentAndDailyQuotaBeforeCallingModel() {
        openResults();
        TrainingCaseConsentService consent=mock(TrainingCaseConsentService.class);
        ReflectionTestUtils.setField(tutor,"consentService",consent);
        when(consent.grantedScopes(f.saved)).thenReturn(Set.of(TrainingCaseConsentService.TEXT));
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("尚未授权");
        when(consent.grantedScopes(f.saved)).thenReturn(Set.of(TrainingCaseConsentService.AI_PROCESSING));
        when(f.events.countByStudentIdAndEventTypeAndCreatedAtAfter(eq(5L),eq(TrainingService.AI_CALL),any())).thenReturn(100L);
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("明天");
        verifyNoInteractions(ai);
    }

    @Test void unavailableGenerationPreservesDraftAndManualSubmission() {
        openResults();
        f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(),SUMMARY)));
        when(ai.followUpTraining(any())).thenThrow(new RuntimeException("timeout"));
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("自行填写");
        assertThat(f.service.stagedDetail(f.student,50L).stages().get(2).answer().get("summary").asText()).isEqualTo(SUMMARY);
        f.service.submitStage(f.student,50L,3);
        assertThatThrownBy(() -> tutor.synthesizeResult(f.student,50L)).hasMessageContaining("已提交");
        verify(ai,times(1)).followUpTraining(any());
    }

    @Test void fictionalCasesStillRequirePerMetricAndFindingAnswers() {
        f.publishable();
        f.service.startStaged(f.student,50L);
        f.service.saveStage(f.student,50L,1,f.node(new ConsultAnswer("肺炎")));
        f.service.submitStage(f.student,50L,1);
        f.service.saveStage(f.student,50L,2,f.node(new OrderAnswer(List.of(new OrderPick("EXAM:3",null)))));
        f.service.submitStage(f.student,50L,2);
        f.service.saveStage(f.student,50L,3,f.node(new ResultAnswer(List.of(),SUMMARY)));
        assertThatThrownBy(() -> f.service.submitStage(f.student,50L,3)).hasMessageContaining("所见");
    }
}
