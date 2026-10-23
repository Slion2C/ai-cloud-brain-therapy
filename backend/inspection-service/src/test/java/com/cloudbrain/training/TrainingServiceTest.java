package com.cloudbrain.training;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.time.LocalDateTime;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingServiceTest {
    final ObjectMapper json=new ObjectMapper();
    final TrainingCaseRepository cases=mock(TrainingCaseRepository.class);
    final TrainingAttemptRepository attempts=mock(TrainingAttemptRepository.class);
    final TrainingAnswerRepository answers=mock(TrainingAnswerRepository.class);
    final TrainingEventRepository events=mock(TrainingEventRepository.class);
    final TrainingInviteRepository invites=mock(TrainingInviteRepository.class);
    final TrainingStudents students=mock(TrainingStudents.class);
    final ExamWorkflowService workflow=mock(ExamWorkflowService.class);
    final ExamAttachmentRepository attachments=mock(ExamAttachmentRepository.class);
    final ExamMediaService media=mock(ExamMediaService.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final TrainingCaseStageRepository stages=mock(TrainingCaseStageRepository.class);
    final TrainingStageAnswerRepository stageAnswers=mock(TrainingStageAnswerRepository.class);
    final TrainingCaseAssignmentStore assignmentStore=mock(TrainingCaseAssignmentStore.class);
    final StagedCaseBuilder builder=mock(StagedCaseBuilder.class);
    final com.cloudbrain.common.internal.client.AiInternalClient ai=mock(com.cloudbrain.common.internal.client.AiInternalClient.class);
    final TrainingService service=new TrainingService(cases,attempts,answers,events,invites,students,workflow,attachments,media,
            stages,stageAnswers,builder,ai,json,tm);
    final DoctorAccount student=account(5L,"student");
    final DoctorAccount teacher=account(7L,"exam");
    TrainingCase trainingCase;
    TrainingAttempt attempt;
    final Map<Integer,TrainingAnswer> savedAnswers=new HashMap<>();
    final List<TrainingEvent> savedEvents=new ArrayList<>();

    static DoctorAccount account(Long id,String role) {
        DoctorAccount d=mock(DoctorAccount.class);
        when(d.getId()).thenReturn(id); when(d.getRoleId()).thenReturn(role); when(d.getEnabled()).thenReturn(true);
        return d;
    }

    @BeforeEach void init() throws Exception {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        List<Source> sources=List.of(new Source("12:1",12L,1,"ORIGINAL_IMAGE","肺窗","肺"),new Source("13:1",13L,1,"ORIGINAL_IMAGE","肺窗","肺"));
        List<Finding> ai=List.of(
                new Finding("右肺上叶","ABNORMAL","结节","6 mm","MODEL_OBSERVATION",List.of("12:1"),""),
                new Finding("纵隔","NORMAL_VISIBLE","未见异常","","MODEL_OBSERVATION",List.of(),"无纵隔窗"));
        trainingCase=new TrainingCase("TC-CHEST-01","胸部 CT 结节","CHEST_CT","ABNORMAL","CHEST_ABNORMAL",1L,2L,1,
                json.writeValueAsString(sources),json.writeValueAsString(ai),
                json.writeValueAsString(new TrainingService.Quality(List.of("仅三张切片"),List.of())),
                json.writeValueAsString(List.of(ai.get(0))),"LIDC-IDRI-0001, CC BY 3.0",null,0,7L);
        ReflectionTestUtils.setField(trainingCase,"id",3L);
        trainingCase.edit(null,null,null,null,null,null,json.writeValueAsString(List.of(
                new TrainingService.AnswerKey(0,"ACCEPT",List.of(),"有来源"),
                new TrainingService.AnswerKey(1,"REJECT",List.of("BEYOND_PROVIDED_SCOPE"),"未提供纵隔窗"))),"两人一致");
        trainingCase.publish(7L);
        when(cases.findById(3L)).thenAnswer(i -> Optional.of(trainingCase));
        when(attempts.findByCaseIdAndStudentId(3L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.lock(3L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.saveAndFlush(any())).thenAnswer(i -> { attempt=i.getArgument(0); ReflectionTestUtils.setField(attempt,"id",40L); return attempt; });
        when(answers.findByAttemptIdAndFindingIndex(eq(40L),anyInt())).thenAnswer(i -> Optional.ofNullable(savedAnswers.get(i.<Integer>getArgument(1))));
        when(answers.save(any())).thenAnswer(i -> { TrainingAnswer a=i.getArgument(0); savedAnswers.put(a.getFindingIndex(),a); return a; });
        when(answers.findByAttemptIdOrderByFindingIndexAsc(40L)).thenAnswer(i -> new TreeMap<>(savedAnswers).values().stream().toList());
        when(events.save(any())).thenAnswer(i -> { savedEvents.add(i.getArgument(0)); return i.getArgument(0); });
        when(events.findByAttemptIdAndEventType(eq(40L),anyString())).thenAnswer(i -> savedEvents.stream()
                .filter(e -> Objects.equals(e.getAttemptId(),40L) && e.getEventType().equals(i.getArgument(1))).toList());
        ExamAttachment file=mock(ExamAttachment.class);
        when(file.getOrderId()).thenReturn(1L); when(file.isReady()).thenReturn(true);
        when(attachments.findById(12L)).thenReturn(Optional.of(file));
        when(media.preview(file,1)).thenReturn(new ExamMediaService.Preview(1,1,"data:image/png;base64,AA",""));
    }

    TrainingService.AnswerInput accept() { return new TrainingService.AnswerInput("ACCEPT",List.of(),null); }

    @Test void detailBeforeSubmitHidesTeacherVersionAndKey() {
        var d=service.start(student,3L);
        assertThat(d.attemptStatus()).isEqualTo("IN_PROGRESS");
        assertThat(d.teacherFindings()).isNull();
        assertThat(d.answerKey()).isNull();
        assertThat(d.disagreementNote()).isNull();
        assertThat(d.aiFindings()).hasSize(2);
    }
    @Test void answerNeedsServerRecordedPreviewOfOneSource() {
        service.start(student,3L);
        assertThatThrownBy(() -> service.answer(student,3L,0,accept())).hasMessage("请先查看原图");
        // A client-reported SOURCE_PREVIEWED is refused, so it cannot unlock answering.
        assertThatThrownBy(() -> service.event(student,3L,new TrainingService.EventInput("SOURCE_PREVIEWED",0,Map.of("ref","12:1"),null)))
                .hasMessageContaining("事件类型无效");
        assertThatThrownBy(() -> service.answer(student,3L,0,accept())).hasMessage("请先查看原图");
        service.preview(student,3L,"12:1");
        var d=service.answer(student,3L,0,accept());
        assertThat(d.previewedRefs()).containsExactly("12:1");
        assertThat(d.answers()).extracting(TrainingService.AnswerView::decision).containsExactly("ACCEPT");
    }
    @Test void findingWithoutSourcesCanBeAnsweredDirectly() {
        service.start(student,3L);
        var d=service.answer(student,3L,1,new TrainingService.AnswerInput("REJECT",List.of("NO_SOURCE"),"没有来源"));
        assertThat(d.answers()).hasSize(1);
    }
    @Test void previewOutsideCaseSourcesIsRejected() {
        assertThatThrownBy(() -> service.preview(student,3L,"99:1")).isInstanceOf(BusinessException.class).hasMessageContaining("不属于本案例");
        assertThatThrownBy(() -> service.preview(student,3L,"13:1")).hasMessageContaining("不可用");
        verify(media,never()).preview(any(ExamAttachment.class),anyInt());
        assertThat(savedEvents).noneMatch(e -> e.getEventType().equals("SOURCE_PREVIEWED"));
    }
    @Test void submitRequiresEveryAnswerAndReasonsForRejects() {
        service.start(student,3L);
        service.preview(student,3L,"12:1");
        service.answer(student,3L,0,accept());
        assertThatThrownBy(() -> service.submit(student,3L)).hasMessageContaining("第2条");
        service.answer(student,3L,1,new TrainingService.AnswerInput("REJECT",List.of(),null));
        assertThatThrownBy(() -> service.submit(student,3L)).hasMessageContaining("至少选一个理由");
        service.answer(student,3L,1,new TrainingService.AnswerInput("REJECT",List.of("BEYOND_PROVIDED_SCOPE"),"只给了肺窗"));
        var d=service.submit(student,3L);
        assertThat(d.attemptStatus()).isEqualTo("SUBMITTED");
        assertThat(d.teacherFindings()).hasSize(1);
        assertThat(d.answerKey()).hasSize(2);
        assertThat(d.disagreementNote()).isEqualTo("两人一致");
        assertThatThrownBy(() -> service.submit(student,3L)).hasMessageContaining("不能重复提交");
        assertThatThrownBy(() -> service.answer(student,3L,0,accept())).hasMessageContaining("不能再修改");
    }
    @Test void invalidReasonCodeAndOtherRolesAreRejected() {
        service.start(student,3L);
        assertThatThrownBy(() -> service.answer(student,3L,1,new TrainingService.AnswerInput("REJECT",List.of("GUESS"),null))).hasMessageContaining("理由编码无效");
        assertThatThrownBy(() -> service.list(teacher)).isInstanceOf(BusinessException.class).hasMessageContaining("学生");
        assertThatThrownBy(() -> service.invites(student)).hasMessageContaining("教师");
    }
    @Test void draftCaseIsHiddenFromStudents() {
        trainingCase.state("DRAFT");
        assertThatThrownBy(() -> service.detail(student,3L)).hasMessageContaining("未发布");
    }

    @Test void studentsOnlySeeCasesAssignedToTheirInviteAndCannotGuessOtherIds() {
        ReflectionTestUtils.setField(service,"assignmentStore",assignmentStore);
        when(student.getTrainingInviteId()).thenReturn(42L);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(trainingCase));
        when(attempts.findByStudentId(5L)).thenReturn(List.of());
        when(assignmentStore.caseIdsForInvite(42L)).thenReturn(Set.of(3L));
        assertThat(service.list(student)).extracting(TrainingService.CaseSummary::id).containsExactly(3L);

        when(assignmentStore.caseIdsForInvite(42L)).thenReturn(Set.of(99L));
        assertThat(service.list(student)).isEmpty();
        when(assignmentStore.isAssigned(42L,3L)).thenReturn(false);
        assertThatThrownBy(() -> service.detail(student,3L)).hasMessageContaining("未发布");
        assertThatThrownBy(() -> service.start(student,3L)).hasMessageContaining("未发布");
    }

    @Test void publishingRequiresAtLeastOneAssignedInvite() {
        ReflectionTestUtils.setField(service,"assignmentStore",assignmentStore);
        trainingCase.state("DRAFT");
        trainingCase.provenanceType("PUBLIC_DATASET");
        trainingCase.confirmPrivacy(teacher.getId());
        trainingCase.challenge("IMAGING",3,null);
        trainingCase.placement("IMAGING","CHEST_CT");
        when(assignmentStore.hasAnyForCase(3L)).thenReturn(false);
        assertThatThrownBy(() -> service.updateCase(teacher,3L,new TrainingService.UpdateCase(
                null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessageContaining("至少分配一个实训场次");
    }

    @Test void leaderboardOnlyRanksStudentsFromTheSameInvite() {
        ReflectionTestUtils.setField(service,"assignmentStore",assignmentStore);
        when(student.getTrainingInviteId()).thenReturn(42L);
        trainingCase.challenge("IMAGING",3,null);
        trainingCase.placement("IMAGING","CHEST_CT");
        TrainingAttempt mine=new TrainingAttempt(3L,5L); ReflectionTestUtils.setField(mine,"id",41L); mine.submit(1.0);
        TrainingAttempt other=new TrainingAttempt(3L,9L); ReflectionTestUtils.setField(other,"id",42L); other.submit(1.0);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(trainingCase));
        when(assignmentStore.caseIdsForInvite(42L)).thenReturn(Set.of(3L));
        when(students.all()).thenReturn(Map.of(
                5L,new TrainingStudents.Student(5L,"S01","S01",42L,true),
                9L,new TrainingStudents.Student(9L,"S02","S02",99L,true)));
        when(attempts.findAll()).thenReturn(List.of(mine,other));
        var board=service.leaderboard(student,null,null);
        assertThat(board.ranking()).extracting(TrainingService.RankRow::studentId).containsExactly("S01");
        assertThat(board.me().rank()).isEqualTo(1);
    }
    @Test void publishingNeedsCompleteAnswerKey() {
        trainingCase.state("DRAFT");
        assertThatThrownBy(() -> service.updateCase(teacher,3L,new TrainingService.UpdateCase(null,null,null,null,null,null,
                List.of(new TrainingService.AnswerKey(0,"ACCEPT",List.of(),null)),null,"PUBLISHED",null,null))).hasMessageContaining("每条AI所见");
        assertThatThrownBy(() -> TrainingService.validateKey(List.of(new TrainingService.AnswerKey(1,"REJECT",List.of(),null)),2,false))
                .hasMessageContaining("关键理由");
    }

    @Test void studentVisibleMetadataChangesAdvanceCaseRevision() {
        trainingCase.state("DRAFT");
        int before = trainingCase.getContentRevision();
        service.updateCase(teacher,3L,new TrainingService.UpdateCase(
                null,null,null,null,null,null,null,null,null,null,null,
                "IMAGING",3,"教师确认的高难度影像题","CHEST_CT","TEACHER"));
        assertThat(trainingCase.getContentRevision()).isEqualTo(before + 1);
    }

    @Test void inviteCodeIsReturnedOnceAndOnlyHashStored() {
        when(invites.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view=service.createInvite(teacher,new TrainingService.CreateInvite("试点第1场",20,LocalDateTime.now().plusHours(8).toString()));
        assertThat(view.code()).matches("[A-Z2-9]{5}-[A-Z2-9]{5}");
        verify(invites).saveAndFlush(argThat(i -> ReflectionTestUtils.getField(i,"codeHash").equals(TrainingService.inviteHash(view.code()))));
        assertThat(TrainingService.inviteHash(view.code().toLowerCase().replace("-",""))).isEqualTo(TrainingService.inviteHash(view.code()));
        assertThatThrownBy(() -> service.createInvite(teacher,new TrainingService.CreateInvite("过期",20,"2020-01-01T00:00:00"))).hasMessageContaining("晚于当前");
    }
    @Test void csvQuotesAndNeutralizesFormulas() {
        assertThat(TrainingService.csv("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(TrainingService.csv("+1")).isEqualTo("\"'+1\"");
        assertThat(TrainingService.csv("-2")).isEqualTo("\"'-2\"");
        assertThat(TrainingService.csv("@SUM")).isEqualTo("\"'@SUM\"");
        assertThat(TrainingService.csv("右肺, 6 mm")).isEqualTo("\"右肺, 6 mm\"");
        assertThat(TrainingService.csv(null)).isEqualTo("\"\"");
    }
    @Test void exportHasBomSessionLabelAndKeyMatch() {
        service.start(student,3L);
        service.preview(student,3L,"12:1");
        service.answer(student,3L,0,accept());
        service.answer(student,3L,1,new TrainingService.AnswerInput("ACCEPT",List.of(),"=cmd"));
        service.submit(student,3L);
        TrainingInvite invite=new TrainingInvite("h","2026 秋 第1场",20,LocalDateTime.now().plusDays(1),7L,TrainingInvite.DOCTOR);
        ReflectionTestUtils.setField(invite,"id",9L);
        when(cases.findAll()).thenReturn(List.of(trainingCase));
        when(invites.findAll()).thenReturn(List.of(invite));
        when(attempts.findAll()).thenReturn(List.of(attempt));
        when(events.findByEventType("SOURCE_PREVIEWED")).thenAnswer(i -> savedEvents.stream().filter(e -> e.getEventType().equals("SOURCE_PREVIEWED")).toList());
        when(students.all()).thenReturn(Map.of(5L,new TrainingStudents.Student(5L,"S01",9L,true)));
        String csv=service.exportCsv(teacher);
        assertThat(csv).startsWith("\uFEFF场次,");
        String[] lines=csv.split("\r\n");
        assertThat(lines).hasSize(3);
        assertThat(lines[1]).contains("\"2026 秋 第1场\"","\"S01\"","\"是\"","\"1\"");
        assertThat(lines[2]).contains("\"否\"","\"'=cmd\"");
    }
    @Test void adminOverviewCountsCasesStudentsAndActiveInvites() {
        service.start(student,3L);
        TrainingInvite live=new TrainingInvite("a","场次A",20,LocalDateTime.now().plusDays(1),7L,TrainingInvite.DOCTOR);
        TrainingInvite expired=new TrainingInvite("b","场次B",20,LocalDateTime.now().minusDays(1),7L,TrainingInvite.DOCTOR);
        when(cases.findAll()).thenReturn(List.of(trainingCase));
        when(attempts.findAll()).thenReturn(List.of(attempt));
        when(invites.findAll()).thenReturn(List.of(live,expired));
        when(students.counts()).thenReturn(new TrainingStudents.Counts(3,2));
        var o=service.adminOverview();
        assertThat(o.casesByStatus()).containsEntry("PUBLISHED",1L).containsEntry("DRAFT",0L);
        assertThat(o.casesByType()).containsEntry("EXAM_FINDINGS",1L);
        assertThat(o.students()).isEqualTo(3); assertThat(o.enabledStudents()).isEqualTo(2);
        assertThat(o.attemptsStarted()).isEqualTo(1); assertThat(o.attemptsSubmitted()).isZero();
        assertThat(o.activeInvites()).isEqualTo(1);
    }
    @Test void adminCanOnlyRetirePublishedCasesAndListHasNoContent() {
        when(attempts.findAll()).thenReturn(List.of());
        when(students.doctorNames()).thenReturn(Map.of(7L,"张医生"));
        when(cases.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(trainingCase));
        var row=service.adminCases().get(0);
        assertThat(row.createdByName()).isEqualTo("张医生");
        assertThat(Arrays.stream(TrainingService.AdminCase.class.getRecordComponents()).map(c -> c.getName()))
                .doesNotContain("answerKey","aiFindings","teacherFindings","sources");
        assertThat(service.retireCase(3L).status()).isEqualTo("RETIRED");
        assertThatThrownBy(() -> service.retireCase(3L)).hasMessageContaining("只有已发布");
    }
    @Test void adminInviteIsMarkedAsAdminCreated() {
        when(invites.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view=service.createInvite(1L,TrainingInvite.ADMIN,new TrainingService.CreateInvite("管理端场次",10,LocalDateTime.now().plusHours(8).toString()));
        assertThat(view.code()).isNotBlank();
        assertThat(view.creatorType()).isEqualTo("ADMIN");
    }
}
