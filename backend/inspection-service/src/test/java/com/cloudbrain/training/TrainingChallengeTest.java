package com.cloudbrain.training;

import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.training.DifficultyContracts;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.StagedContracts.*;
import com.cloudbrain.training.TrainingService.*;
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

/** Challenge board: score rates, points, ranking order, publish and star-lock rules, AI suggestion handling. */
class TrainingChallengeTest {
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final TrainingCaseRepository cases=mock(TrainingCaseRepository.class);
    final TrainingAttemptRepository attempts=mock(TrainingAttemptRepository.class);
    final TrainingAnswerRepository answers=mock(TrainingAnswerRepository.class);
    final TrainingEventRepository events=mock(TrainingEventRepository.class);
    final TrainingStudents students=mock(TrainingStudents.class);
    final TrainingCaseStageRepository stages=mock(TrainingCaseStageRepository.class);
    final TrainingStageAnswerRepository stageAnswers=mock(TrainingStageAnswerRepository.class);
    final AiInternalClient ai=mock(AiInternalClient.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final TrainingService service=new TrainingService(cases,attempts,answers,events,mock(TrainingInviteRepository.class),students,
            mock(ExamWorkflowService.class),mock(ExamAttachmentRepository.class),mock(ExamMediaService.class),stages,stageAnswers,
            mock(StagedCaseBuilder.class),ai,json,tm);
    final DoctorAccount me=TrainingServiceTest.account(5L,"student");
    final DoctorAccount teacher=TrainingServiceTest.account(7L,"doctor");
    final List<TrainingAttempt> allAttempts=new ArrayList<>();

    @BeforeEach void init() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        when(attempts.findAll()).thenAnswer(i -> List.copyOf(allAttempts));
        when(stages.findByCaseIdOrderByStageNoAsc(anyLong())).thenReturn(List.of());
        when(stageAnswers.findByAttemptIdAndStageNo(anyLong(),anyInt())).thenReturn(Optional.empty());
    }

    TrainingCase exam(long id,String topic,Integer stars) { return exam(id,topic,stars,"CHEST_CT"); }
    TrainingCase exam(long id,String topic,Integer stars,String profile) {
        List<Finding> ai=List.of(new Finding("右肺","ABNORMAL","结节","","MODEL_OBSERVATION",List.of(),""),
                new Finding("纵隔","NORMAL_VISIBLE","未见异常","","MODEL_OBSERVATION",List.of(),""));
        try {
            TrainingCase c=new TrainingCase("TC-"+id,"病例"+id,profile,"ABNORMAL",null,1L,2L,1,"[]",json.writeValueAsString(ai),
                    json.writeValueAsString(new Quality(List.of(),List.of())),"[]","虚构",null,0,7L);
            ReflectionTestUtils.setField(c,"id",id);
            c.answerKey(json.writeValueAsString(List.of(new AnswerKey(0,"ACCEPT",List.of(),null),new AnswerKey(1,"REJECT",List.of("OTHER"),null))));
            c.challenge(topic,stars,null);
            c.placement(TrainingService.trackOf(c),profile);
            c.publish(7L);
            when(cases.findById(id)).thenReturn(Optional.of(c));
            return c;
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    TrainingAttempt submitted(long caseId,long student,double rate,LocalDateTime at) {
        TrainingAttempt a=new TrainingAttempt(caseId,student);
        ReflectionTestUtils.setField(a,"id",1000+allAttempts.size()*1L);
        a.submit(rate);
        ReflectionTestUtils.setField(a,"submittedAt",at);
        allAttempts.add(a);
        return a;
    }
    Map<Long,TrainingStudents.Student> people(Object... idNameEnabled) {
        Map<Long,TrainingStudents.Student> m=new HashMap<>();
        for(int i=0;i<idNameEnabled.length;i+=3) m.put((Long)idNameEnabled[i],new TrainingStudents.Student((Long)idNameEnabled[i],(String)idNameEnabled[i+1],null,(Boolean)idNameEnabled[i+2]));
        return m;
    }

    // ---------- scoring ----------

    @Test void stagedRateWeightsAndRedistributesWithoutKeyQuestions() {
        OrderScore order=new OrderScore(2,1,List.of("LAB:5"),List.of(),List.of());        // 0.5
        ResultScore result=new ResultScore(2,2,2,1);                                      // 0.75
        assertThat(TrainingService.stagedRate(new ConsultScore(10,4,4,2,List.of("a","b")),order,result))
                .isCloseTo(0.3*0.5+0.3*0.5+0.4*0.75,within(1e-9));
        // Non-interactive consult: 3/7 order + 4/7 result.
        assertThat(TrainingService.stagedRate(null,order,result)).isCloseTo((0.3*0.5+0.4*0.75)/0.7,within(1e-9));
        assertThat(TrainingService.stagedRate(new ConsultScore(0,0,0,0,List.of()),order,result)).isCloseTo((0.3*0.5+0.4*0.75)/0.7,within(1e-9));
    }
    @Test void unnecessaryOrdersCostTenPercentEachAndFloorAtZero() {
        assertThat(TrainingService.orderRate(new OrderScore(2,2,List.of(),List.of("a","b"),List.of("c")))).isCloseTo(0.8,within(1e-9));
        assertThat(TrainingService.orderRate(new OrderScore(2,1,List.of("x"),List.of("a","b","c","d","e","f"),List.of()))).isZero();
    }
    @Test void pointsAreRateTimesStarsTimesTwenty() {
        assertThat(TrainingService.points(1.0,5)).isEqualTo(100);
        assertThat(TrainingService.points(0.5,1)).isEqualTo(10);
        assertThat(TrainingService.points(0.8333,4)).isEqualTo(67);
    }
    @Test void attemptRateIsClampedAndStoredWithFourDecimals() {
        TrainingAttempt a=new TrainingAttempt(1L,5L);
        a.submit(1.2);
        assertThat(a.getScoreRate()).isEqualByComparingTo("1.0000");
        TrainingAttempt b=new TrainingAttempt(1L,5L);
        b.submit(2.0/3);
        assertThat(b.getScoreRate()).isEqualByComparingTo("0.6667");
    }
    @Test void singleExamSubmitWritesMatchedShare() {
        exam(3L,"RESPIRATORY",2);
        TrainingAttempt a=new TrainingAttempt(3L,5L);
        ReflectionTestUtils.setField(a,"id",40L);
        when(attempts.lock(3L,5L)).thenReturn(Optional.of(a));
        when(attempts.findByCaseIdAndStudentId(3L,5L)).thenReturn(Optional.of(a));
        TrainingAnswer x=new TrainingAnswer(40L,0), y=new TrainingAnswer(40L,1);
        x.answer("ACCEPT","[]",null); y.answer("ACCEPT","[]",null);            // second should have been REJECT
        when(answers.findByAttemptIdOrderByFindingIndexAsc(40L)).thenReturn(List.of(x,y));
        CaseDetail d=service.submit(me,3L);
        assertThat(a.getScoreRate()).isEqualByComparingTo("0.5000");
        assertThat(d.scoreRate()).isEqualTo(0.5);
        assertThat(d.points()).isEqualTo(20);                                   // 0.5 x 2 stars x 20
        assertThat(d.topic()).isEqualTo("RESPIRATORY");                      // revealed after submitting
        assertThat(d.track()).isEqualTo("IMAGING");
        assertThat(d.group()).isEqualTo("CHEST_CT");
    }
    @Test void topicIsHiddenFromStudentsUntilSubmitted() {
        TrainingCase c=exam(3L,"RESPIRATORY",2);
        c.provenanceType("AUTHORIZED_DEIDENTIFIED");
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(c));
        when(attempts.findByStudentId(5L)).thenReturn(List.of());
        CaseSummary row=service.list(me).get(0);
        assertThat(row.topic()).isNull();
        assertThat(row.track()).isEqualTo("IMAGING");
        assertThat(row.origin()).isEqualTo("TEACHER");
        assertThat(row.provenanceType()).isEqualTo("AUTHORIZED_DEIDENTIFIED");
        assertThat(row.publishedAt()).isNotNull();
        assertThat(row.fresh()).isTrue();
        assertThat(service.detail(me,3L).topic()).isNull();
        c.origin("LIBRARY");
        assertThat(service.list(me).get(0).fresh()).isFalse();
    }

    // ---------- leaderboard ----------

    @Test void rankingSortsByPointsThenAverageThenEarlierSubmissionAndSkipsDisabled() {
        TrainingCase easy=exam(1L,"ENDOCRINE",1), hard=exam(2L,"HEMATOLOGY",4);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(hard,easy));
        LocalDateTime t=LocalDateTime.of(2026,9,1,8,0);
        submitted(2L,5L,0.5,t.plusHours(2));                 // me: 40 pts, avg 0.5
        submitted(2L,6L,0.25,t);  submitted(1L,6L,1.0,t);    // S06: 20 + 20 = 40 pts, avg 0.625
        submitted(2L,7L,0.5,t.plusHours(1));                 // S07: 40 pts, avg 0.5, earlier than me
        submitted(2L,8L,1.0,t);                              // disabled: excluded
        when(students.all()).thenReturn(people(5L,"S05",true,6L,"S06",true,7L,"S07",true,8L,"S08",false));

        Leaderboard board=service.leaderboard(me,null,null);
        assertThat(board.ranking()).extracting(RankRow::studentId).containsExactly("S06","S07","S05");
        assertThat(board.ranking()).extracting(RankRow::points).containsExactly(40,40,40);
        assertThat(board.me()).isEqualTo(new Standing(3,40,1,0.5));
        assertThat(board.ranking().get(2).me()).isTrue();

        // Every track is listed; inside a group cases go by stars. The hard case shows the average once 3 enabled students submitted.
        assertThat(board.tracks()).extracting(LeaderTrack::track).containsExactly("CLINICAL","IMAGING","ECG","LAB");
        LeaderTrack imaging=board.tracks().get(1);
        assertThat(imaging.groups()).extracting(LeaderGroup::group).containsExactly("CHEST_CT");
        LeaderCase h=imaging.groups().get(0).cases().get(1);
        assertThat(h.challengers()).isEqualTo(3);
        assertThat(h.avgRate()).isCloseTo((0.5+0.25+0.5)/3,within(1e-4));
        assertThat(h.myPoints()).isEqualTo(40);
        assertThat(h.maxPoints()).isEqualTo(80);
        assertThat(h.topic()).isEqualTo("HEMATOLOGY");      // I submitted it
        LeaderCase e=imaging.groups().get(0).cases().get(0);
        assertThat(e.topic()).isNull();
        assertThat(e.avgRate()).isNull();                   // only one submission
        assertThat(e.myStatus()).isEqualTo("NOT_STARTED");
        assertThat(e.myRate()).isNull();
    }
    @Test void trackBoardOnlyCountsThatTrack() {
        TrainingCase ecg=exam(1L,"CARDIO",1,"ECG_12LEAD"), ct=exam(2L,"HEMATOLOGY",4);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(ecg,ct));
        submitted(1L,6L,1.0,LocalDateTime.now());
        submitted(2L,5L,0.5,LocalDateTime.now());
        when(students.all()).thenReturn(people(5L,"S05",true,6L,"S06",true));
        Leaderboard board=service.leaderboard(me,"ECG",null);
        assertThat(board.ranking()).extracting(RankRow::studentId).containsExactly("S06");
        assertThat(board.me().rank()).isNull();
        assertThat(service.leaderboard(me,"IMAGING","CHEST_CT").ranking()).extracting(RankRow::studentId).containsExactly("S05");
        assertThat(service.leaderboard(me,"IMAGING","HEAD_CT").ranking()).isEmpty();
        assertThatThrownBy(() -> service.leaderboard(me,"BOGUS",null)).hasMessage("专栏无效");
        assertThatThrownBy(() -> service.leaderboard(me,"ECG","CBC")).hasMessage("分组不属于该专栏");
        assertThatThrownBy(() -> service.leaderboard(me,null,"CBC")).hasMessage("请先选择专栏");
    }
    @Test void casesInsideTopicAreOrderedByStars() {
        TrainingCase a=exam(1L,"CARDIO",4), b=exam(2L,"CARDIO",2), c=exam(3L,"CARDIO",3);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(a,b,c));
        when(students.all()).thenReturn(Map.of());
        assertThat(service.leaderboard(me,null,null).tracks().get(1).groups().get(0).cases()).extracting(LeaderCase::difficulty).containsExactly(2,3,4);
    }
    @Test void teachersCannotReadTheStudentBoard() {
        assertThatThrownBy(() -> service.leaderboard(teacher,null,null)).hasMessageContaining("学生");
    }
    @Test void boardShowsDisplayIdInsteadOfLoginUsername() {
        TrainingCase ct=exam(1L,"HEMATOLOGY",2);
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(ct));
        submitted(1L,6L,1.0,LocalDateTime.now());
        when(students.all()).thenReturn(Map.of(6L,new TrainingStudents.Student(6L,"login06","小白菜",null,true)));
        assertThat(service.leaderboard(me,null,null).ranking()).extracting(RankRow::studentId).containsExactly("小白菜");
    }

    // ---------- student profile ----------

    @Test void studentEditsOwnDisplayId() {
        when(me.getUsername()).thenReturn("S05"); when(me.getName()).thenReturn("S05");
        assertThat(service.profile(me)).isEqualTo(new StudentProfile("S05","S05"));
        assertThat(service.updateProfile(me,new ProfileEdit("  小白_2026 "))).isEqualTo(new StudentProfile("S05","小白_2026"));
        verify(students).updateDisplayName(5L,"小白_2026");
    }
    @Test void displayIdMustBeValidAndUnique() {
        for(String bad:new String[]{null,"","a","12345678901234567","a b","x@y","<b>"})
            assertThatThrownBy(() -> service.updateProfile(me,new ProfileEdit(bad))).hasMessageContaining("2 到 16 位");
        when(students.displayNameTaken("S06",5L)).thenReturn(true);
        assertThatThrownBy(() -> service.updateProfile(me,new ProfileEdit("S06"))).hasMessageContaining("已被使用");
        verify(students,never()).updateDisplayName(anyLong(),anyString());
    }
    @Test void onlyStudentsHaveAProfile() {
        assertThatThrownBy(() -> service.profile(teacher)).hasMessageContaining("学生");
        assertThatThrownBy(() -> service.updateProfile(teacher,new ProfileEdit("老师"))).hasMessageContaining("学生");
        verify(students,never()).updateDisplayName(anyLong(),anyString());
    }

    // ---------- teacher rules ----------

    @Test void publishingNeedsTopicAndStars() {
        TrainingCase c=exam(4L,null,null);
        c.state("DRAFT");
        // Every case type needs a provenance type and a privacy confirmation before anything else.
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessage("请选择数据来源类型");
        c.provenanceType("PUBLIC_DATASET");
        c.confirmPrivacy(7L);
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessage("发布前请选择专题和难度星级");
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,"XX",null,null)))
                .hasMessage("专题无效");
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,6,null)))
                .hasMessageContaining("1到5");
        TeacherCase v=service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null,"NEURO",3,"需要鉴别"));
        assertThat(v.status()).isEqualTo("PUBLISHED");
        assertThat(v.topic()).isEqualTo("NEURO");
        assertThat(v.difficulty()).isEqualTo(3);
        assertThat(v.difficultyNote()).isEqualTo("需要鉴别");
        assertThat(v.track()).isEqualTo("IMAGING");
        assertThat(v.group()).isEqualTo("CHEST_CT");       // defaulted from the profile
    }
    @Test void groupMustBelongToTheCaseTrackAndOriginIsChecked() {
        TrainingCase c=exam(4L,"NEURO",3);
        c.state("DRAFT");
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,null,null,"FEVER",null)))
                .hasMessage("分组不属于该专栏");
        assertThatThrownBy(() -> service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,"X")))
                .hasMessage("题目来源无效");
        TeacherCase v=service.updateCase(teacher,4L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,null,null,"OTHER","LIBRARY"));
        assertThat(v.group()).isEqualTo("OTHER");
        assertThat(v.origin()).isEqualTo("LIBRARY");
    }
    @Test void starsAreLockedOnceAnyoneStarted() {
        exam(2L,"HEMATOLOGY",4);
        // stars also decide which reference ranges a lab reading shows, so an unfinished attempt already freezes them
        allAttempts.add(new TrainingAttempt(2L,7L));
        assertThatThrownBy(() -> service.updateCase(teacher,2L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,5,null)))
                .hasMessage("已有学生作答，不能再修改难度");
        submitted(2L,6L,0.5,LocalDateTime.now());
        assertThatThrownBy(() -> service.updateCase(teacher,2L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,5,null)))
                .hasMessage("已有学生作答，不能再修改难度");
        // Same value and topic changes are still allowed.
        assertThat(service.updateCase(teacher,2L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,"GENERAL",4,null)).topic()).isEqualTo("GENERAL");
    }

    // ---------- AI suggestion ----------

    @Test void aiSuggestionIsStoredButDoesNotChangeConfirmedStars() {
        exam(2L,"HEMATOLOGY",2);
        when(ai.rateTrainingDifficulty(any())).thenReturn(new DifficultyContracts.Result(4,List.of("关键线索需主动问出")));
        TeacherCase v=service.aiDifficulty(teacher,2L);
        assertThat(v.difficultyAi()).isEqualTo(4);
        assertThat(v.difficultyAiReasons()).containsExactly("关键线索需主动问出");
        assertThat(v.difficulty()).isEqualTo(2);
        verify(ai).rateTrainingDifficulty(argThat(r -> r.features().contains("aiFindings") && r.features().contains("REJECT")));
    }
    @Test void outOfRangeOrFailingAiIsReportedAsManualFallback() {
        TrainingCase c=exam(2L,"HEMATOLOGY",2);
        when(ai.rateTrainingDifficulty(any())).thenReturn(new DifficultyContracts.Result(7,List.of()));
        assertThatThrownBy(() -> service.aiDifficulty(teacher,2L)).isInstanceOf(BusinessException.class).hasMessage("AI 评估结果无效，请手动选择星级");
        when(ai.rateTrainingDifficulty(any())).thenThrow(new IllegalStateException("connection refused"));
        assertThatThrownBy(() -> service.aiDifficulty(teacher,2L)).hasMessage("AI 评估暂不可用，请手动选择星级");
        assertThat(c.getDifficultyAi()).isNull();
        assertThatThrownBy(() -> service.aiDifficulty(me,2L)).hasMessageContaining("教师");
    }
}
