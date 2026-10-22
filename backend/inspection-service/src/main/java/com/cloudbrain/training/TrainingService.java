package com.cloudbrain.training;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.training.DifficultyContracts;
import com.cloudbrain.common.training.TrainingDraftContracts;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.concurrent.*;

/**
 * Student practice on published case snapshots. The server decides what a student may see:
 * teacher findings, answer key and disagreement note are only returned after the attempt is submitted,
 * and an answer is only accepted after the server itself recorded a preview of one of the finding's sources.
 */
@Service
public class TrainingService {
    @Autowired(required=false)
    @org.springframework.context.annotation.Lazy
    private TrainingLearningService learning;
    public static final Set<String> REASONS = Set.of("NO_SOURCE","WRONG_SIDE_OR_ORGAN","FABRICATED_VALUE",
            "BEYOND_PROVIDED_SCOPE","POOR_QUALITY","SOURCE_CONFLICT","OTHER");
    static final Set<String> CATEGORIES = Set.of("NORMAL","ABNORMAL","LOW_QUALITY","INCOMPLETE","SOURCE_CONFLICT");
    static final Set<String> CLIENT_EVENTS = Set.of("CASE_OPENED","FINDING_VIEWED","KEY_VIEWED","CONSULT_LIST_OPENED");
    static final String PREVIEWED = "SOURCE_PREVIEWED";
    static final String FREE_QUESTION = "FREE_QUESTION", AI_CALL = "AI_CALL";
    static final Set<String> TEACHER_ROLES = Set.of("doctor","exam","lab");
    /** Clinical topics shown to students. category (the trap type) stays teacher-only because it gives the answer away. */
    static final Map<String,String> TOPICS;
    static {
        Map<String,String> t=new LinkedHashMap<>();
        t.put("RESPIRATORY","呼吸"); t.put("CARDIO","心血管"); t.put("DIGESTIVE","消化"); t.put("ENDOCRINE","内分泌代谢");
        t.put("HEMATOLOGY","血液"); t.put("NEURO","神经"); t.put("NEPHRO","肾脏泌尿"); t.put("OBGYN","妇产");
        t.put("IMAGING","影像判读"); t.put("GENERAL","综合");
        TOPICS=Collections.unmodifiableMap(t);
    }
    /**
     * Student-side columns. Clinical cases are grouped by chief complaint, not by organ system, because a system label
     * would give the diagnosis direction away; their topic is only shown to a student after submitting. The other
     * columns are grouped by exam or lab item, which says nothing about the answer.
     */
    static final Map<String,String> TRACKS;
    static final Map<String,Map<String,String>> GROUPS;
    static final String OTHER_GROUP="OTHER";
    static {
        Map<String,String> t=new LinkedHashMap<>();
        t.put("CLINICAL","临床思维"); t.put("IMAGING","影像识别"); t.put("ECG","心电图判读"); t.put("LAB","检验判读");
        TRACKS=Collections.unmodifiableMap(t);
        Map<String,Map<String,String>> g=new LinkedHashMap<>();
        g.put("CLINICAL",groups("FEVER","发热","CHEST","胸痛与心悸","ABDOMEN","腹痛","FATIGUE","乏力","DIZZY","头晕","URINE","排尿与口渴异常","COUGH","咳嗽与气促","HEADACHE","头痛","EDEMA","水肿","JOINT","关节与腰背痛"));
        g.put("IMAGING",groups("HEAD_CT","头颅 CT","CHEST_CT","胸部 CT","ABDOMINAL_US","腹部超声"));
        g.put("ECG",groups("ECG_12LEAD","十二导联心电图"));
        g.put("LAB",groups("CBC","血常规","CHEM","生化","ENDO","内分泌","URINE_STOOL","尿便","INFECTION","感染与炎症","COAG","凝血","CARDIAC","心肌标志物","TUMOR","肿瘤标志物"));
        GROUPS=Collections.unmodifiableMap(g);
    }
    private static Map<String,String> groups(String... codeLabel) {
        Map<String,String> m=new LinkedHashMap<>();
        for(int i=0;i<codeLabel.length;i+=2) m.put(codeLabel[i],codeLabel[i+1]);
        m.put(OTHER_GROUP,"其他");
        return Collections.unmodifiableMap(m);
    }
    static final Set<String> ORIGINS=Set.of("LIBRARY","TEACHER");
    /** A teacher-published case counts as new for this many days after publishing. */
    static final int FRESH_DAYS=14;
    static final int LAB_STAGE=1;
    /** Staged score weights; without active questioning the consult weight is shared by the other two in proportion. */
    static final double W_CONSULT=0.3, W_ORDER=0.3, W_RESULT=0.4;
    /** Each unnecessary order item costs this much of the order rate (floored at 0). */
    static final double UNNECESSARY_PENALTY=0.1;
    static final int POINTS_PER_STAR=20;
    /** Case average rate is only shown once this many students submitted, so one student's score cannot be inferred. */
    static final int MIN_FOR_AVERAGE=3;
    static final String AI_UNAVAILABLE="AI 评估暂不可用，请手动选择星级";

    public record Quality(List<String> qualityIssues, List<String> missingInformation) {}
    public record AnswerKey(int findingIndex, String expected, List<String> keyReasons, String note) {}
    public record AnswerInput(String decision, List<String> reasons, String note) {}
    public record AnswerView(int findingIndex, String decision, List<String> reasons, String note, LocalDateTime answeredAt) {}
    public record EventInput(String type, Integer findingIndex, Map<String,Object> payload, String clientTime) {}
    public record CaseSummary(Long id, String caseCode, String title, String profile, String category, int findingCount,
            String attemptStatus, LocalDateTime submittedAt, String caseType, int currentStage, String topic, Integer difficulty,
            Double scoreRate, Integer points, String track, String group, String origin, String provenanceType,
            LocalDateTime publishedAt, boolean fresh) {}
    public record CaseDetail(Long id, String caseCode, String title, String profile, String category, String provenanceType,
            String provenance, String derivationNote, List<Source> sources, List<Finding> aiFindings, List<String> qualityIssues,
            List<String> missingInformation, String attemptStatus, LocalDateTime startedAt, LocalDateTime submittedAt,
            List<AnswerView> answers, List<String> previewedRefs,
            List<Finding> teacherFindings, List<AnswerKey> answerKey, String disagreementNote,
            String topic, Integer difficulty, Double scoreRate, Integer points, String track, String group, String origin) {}

    public record CreateCase(Long orderId, Long taskId, String caseCode, String title, String category, String scenarioId,
            String provenanceType, String provenance, String derivationNote, Integer sortOrder, String topic, String group) {
        public CreateCase(Long orderId, Long taskId, String caseCode, String title, String category, String scenarioId,
                String provenance, String derivationNote, Integer sortOrder, String topic) {
            this(orderId,taskId,caseCode,title,category,scenarioId,null,provenance,derivationNote,sortOrder,topic,null);
        }
    }
    /** group is checked against the case's track, which follows from the case type (see {@link #trackOf}). */
    public record UpdateCase(String title, String category, String scenarioId, String provenance, String derivationNote,
            Integer sortOrder, List<AnswerKey> answerKey, String disagreementNote, String status, String provenanceType, Boolean privacyConfirmed,
            String topic, Integer difficulty, String difficultyNote, String group, String origin) {
        public UpdateCase(String title, String category, String scenarioId, String provenance, String derivationNote,
                Integer sortOrder, List<AnswerKey> answerKey, String disagreementNote, String status, String provenanceType, Boolean privacyConfirmed) {
            this(title,category,scenarioId,provenance,derivationNote,sortOrder,answerKey,disagreementNote,status,provenanceType,privacyConfirmed,null,null,null);
        }
        public UpdateCase(String title, String category, String scenarioId, String provenance, String derivationNote,
                Integer sortOrder, List<AnswerKey> answerKey, String disagreementNote, String status, String provenanceType, Boolean privacyConfirmed,
                String topic, Integer difficulty, String difficultyNote) {
            this(title,category,scenarioId,provenance,derivationNote,sortOrder,answerKey,disagreementNote,status,provenanceType,privacyConfirmed,
                    topic,difficulty,difficultyNote,null,null);
        }
    }
    public record MediaReviewInput(Boolean confirmed) {}
    public record TeacherCase(Long id, String caseCode, String title, String profile, String category, String scenarioId,
            String status, Long sourceOrderId, Long sourceTaskId, int sourceVersion, String provenance, String derivationNote,
            int sortOrder, List<Source> sources, List<Finding> aiFindings, List<Finding> teacherFindings,
            List<AnswerKey> answerKey, String disagreementNote, LocalDateTime publishedAt, long submittedCount,
            String caseType, String provenanceType, LocalDateTime privacyConfirmedAt, List<TeacherStage> stages, List<String> privacyHits,
            List<String> mediaReviewIssues,
            LocalDateTime mediaReviewConfirmedAt,
            boolean capturedVisit, JsonNode deidentifyReport, List<CaptureEventView> captureTimeline,
            String topic, Integer difficulty, String difficultyNote, Integer difficultyAi, List<String> difficultyAiReasons, LocalDateTime difficultyAiAt,
            String track, String group, String origin, int contentRevision, String consentStatus,
            LocalDateTime consentExpiresAt, LocalDateTime consentDecidedAt, List<Long> assignedInviteIds,
            Boolean medicalReviewApproved, String medicalReviewStatus, String medicalReviewNote, String reviewPreferredName) {}
    public record CreateStaged(Long registrationId, String caseCode, String title, String category, String provenanceType,
            String provenance, String derivationNote, Integer sortOrder, String topic, String group) {
        public CreateStaged(Long registrationId, String caseCode, String title, String category, String provenanceType,
                String provenance, String derivationNote, Integer sortOrder, String topic) {
            this(registrationId,caseCode,title,category,provenanceType,provenance,derivationNote,sortOrder,topic,null);
        }
    }
    /** Lab-reading case frozen from the lab results of one visit; category is the trap type (default ABNORMAL). */
    public record CreateLabReading(Long registrationId, String caseCode, String title, String category, String provenanceType,
            String provenance, String derivationNote, Integer sortOrder, String topic, String group) {}
    public record StageEdit(JsonNode content, JsonNode key) {}
    public record TeacherStage(int stageNo, String stageType, JsonNode content, JsonNode key) {}
    /** status: LOCKED (content withheld), OPEN (answerable), SUBMITTED (key and score included). */
    public record StageView(int stageNo, String stageType, String status, JsonNode content, JsonNode answer, Object key,
            JsonNode score, LocalDateTime submittedAt) {}
    public record ResultKeyView(List<AnswerKey> findings, List<LabKey> labs, List<TeacherExam> teacherFindings, String summary, String rationale) {}
    public record StagedDetail(Long id, String caseCode, String title, String category, String provenanceType, String provenance,
            String derivationNote, String attemptStatus, int currentStage, LocalDateTime startedAt, LocalDateTime submittedAt,
            List<StageView> stages, List<AnswerView> findingAnswers, List<String> previewedRefs, String disagreementNote,
            String topic, Integer difficulty, Double scoreRate, Integer points, String track, String group, String origin) {}
    /**
     * avgRate is null until {@link #MIN_FOR_AVERAGE} students submitted. my* fields and topic are null before the student
     * submits. fresh marks a teacher-published case within {@link #FRESH_DAYS} days of publishing.
     */
    public record LeaderCase(Long id, String caseCode, String title, String caseType, Integer difficulty, long challengers, Double avgRate,
            String myStatus, Double myRate, Integer myPoints, int maxPoints, String origin, LocalDateTime publishedAt, boolean fresh, String topic,
            String provenanceType) {}
    public record LeaderGroup(String group, String label, List<LeaderCase> cases) {}
    public record LeaderTrack(String track, String label, List<LeaderGroup> groups) {}
    /** studentId is the student's display ID, never the login username (unless the student kept the default). */
    public record RankRow(int rank, String studentId, int points, int solved, double avgRate, boolean me) {}
    public record StudentProfile(String username, String displayName) {}
    public record ProfileEdit(String displayName) {}
    /** rank is null while the student has no submission in scope. */
    public record Standing(Integer rank, int points, int solved, Double avgRate) {}
    /** tracks always lists every published case; track and group only narrow the ranking and "me". */
    public record Leaderboard(String track, String group, Standing me, List<LeaderTrack> tracks, List<RankRow> ranking) {}
    public record CreateInvite(String label, Integer maxUses, String expiresAt) {}
    public record UpdateInvite(String label, Integer maxUses, String expiresAt, Boolean enabled) {}
    public record CaseAssignmentUpdate(List<Long> inviteIds) {}
    public record CaseAssignment(Long caseId, Long inviteId) {}
    public record InviteView(Long id, String label, int maxUses, int usedCount, LocalDateTime expiresAt, boolean enabled,
            LocalDateTime createdAt, String code, String creatorType) {}
    /** Admin supervision: counts and metadata only, never case content or answer keys. */
    public record AdminOverview(Map<String,Long> casesByStatus, Map<String,Long> casesByType, long draftsAwaitingPrivacy,
            long students, long enabledStudents, long attemptsStarted, long attemptsSubmitted, long submittedLast7Days, long activeInvites,
            long aiCallsLast7Days) {}
    public record AdminCase(Long id, String caseCode, String title, String caseType, String category, String provenanceType, String status,
            Long createdBy, String createdByName, LocalDateTime publishedAt, Long privacyConfirmedBy, String privacyConfirmedByName,
            LocalDateTime privacyConfirmedAt, long startedCount, long submittedCount, LocalDateTime updatedAt) {}
    public record SourceVisitView(Long registrationId, String patientName, Integer age, String gender, LocalDate visitDate,
            String departmentName, String status, boolean triageReady, boolean consultationReady, int examCount,
            int confirmedExamCount, int labCount, int completedLabCount, List<String> missingStages, boolean ready) {}
    public record CaptureEventView(String eventType, String status, int sourceCount, String versionHash, String summary, LocalDateTime createdAt) {}
    public record CaptureJobView(Long captureJobId, Long registrationId, String status, String currentStage, int progress,
            String failureReason, Long caseId, String sourceVersionHash, List<CaptureEventView> timeline,
            LocalDateTime createdAt, LocalDateTime updatedAt) {}
    public record CaptureRequest(Long registrationId) {}

    private static final char[] CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final Logger log = LoggerFactory.getLogger(TrainingService.class);
    private final SecureRandom random = new SecureRandom();
    private final TrainingCaseRepository cases;
    private final TrainingAttemptRepository attempts;
    private final TrainingAnswerRepository answers;
    private final TrainingEventRepository events;
    private final TrainingInviteRepository invites;
    private final TrainingStudents students;
    private final ExamWorkflowService workflow;
    private final ExamAttachmentRepository attachments;
    private final ExamMediaService media;
    private final TrainingCaseStageRepository stages;
    private final TrainingStageAnswerRepository stageAnswers;
    private final StagedCaseBuilder builder;
    private final AiInternalClient ai;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    @Autowired private TrainingVisitReader visits;
    @Autowired private TrainingCaptureJobRepository captureJobs;
    @Autowired private TrainingCaptureEventRepository captureEvents;
    @PersistenceContext private EntityManager entityManager;
    private final Object captureMutex = new Object();
    private final ExecutorService captureWorkers = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "training-capture"); t.setDaemon(true); return t; });
    /** Null in isolated unit tests written before session scoping was introduced. Production always injects it. */
    @Autowired(required = false)
    private TrainingCaseAssignmentStore assignmentStore;
    @Autowired
    private TrainingCaseConsentService consentService;
    @Autowired
    private TrainingMedicalReview medicalReview;

    public TrainingService(TrainingCaseRepository cases, TrainingAttemptRepository attempts, TrainingAnswerRepository answers,
            TrainingEventRepository events, TrainingInviteRepository invites, TrainingStudents students, ExamWorkflowService workflow,
            ExamAttachmentRepository attachments, ExamMediaService media, TrainingCaseStageRepository stages,
            TrainingStageAnswerRepository stageAnswers, StagedCaseBuilder builder, AiInternalClient ai, ObjectMapper json, PlatformTransactionManager tm) {
        this.cases=cases; this.attempts=attempts; this.answers=answers; this.events=events; this.invites=invites; this.students=students;
        this.workflow=workflow; this.attachments=attachments; this.media=media;
        this.stages=stages; this.stageAnswers=stageAnswers; this.builder=builder; this.ai=ai; this.json=json; this.tx=new TransactionTemplate(tm);
    }
    @PreDestroy void stopCaptureWorkers() { captureWorkers.shutdownNow(); }
    @EventListener(ApplicationReadyEvent.class) void recoverCaptureJobs() {
        if (captureJobs == null) return;
        // A service can be restarted while another instance is still processing a
        // job.  Do not mark every non-terminal row as failed: only rows that have
        // stopped receiving heartbeats for a grace period can be considered
        // abandoned.  This makes recovery safe during rolling deploys while
        // still exposing crashed jobs for retry.
        failExpiredCaptureJobs();
    }

    /** Also recover abandoned leases after startup; rolling restarts do not
     * have to wait for a second restart before a crashed worker is retryable. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelayString = "${cloudbrain.training.capture.recovery-ms:60000}")
    void recoverExpiredCaptureJobs() {
        if (captureJobs != null) failExpiredCaptureJobs();
    }

    private void failExpiredCaptureJobs() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusMinutes(10);
        tx.executeWithoutResult(s -> captureJobs.failExpired(now, staleBefore));
    }

    // ---------- student ----------

    public List<CaseSummary> list(DoctorAccount d) {
        requireStudent(d);
        return tx.execute(s -> {
            if (consentService != null) consentService.expirePending();
            Map<Long,TrainingAttempt> mine=attempts.findByStudentId(d.getId()).stream()
                    .collect(Collectors.toMap(TrainingAttempt::getCaseId,a -> a));
            Set<Long> allowedCaseIds=allowedCaseIds(d);
            return cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED").stream()
                    .filter(c -> allowedCaseIds == null || allowedCaseIds.contains(c.getId()))
                    .filter(c -> consentService == null || consentService.studentVisible(c)).map(c -> {
                int findingCount=studentFindings(c).size();
                // Expiry can retire a case while this managed list is being mapped.
                if (!"PUBLISHED".equals(c.getStatus())) return null;
                TrainingAttempt a=mine.get(c.getId());
                return new CaseSummary(c.getId(),c.getCaseCode(),c.getTitle(),c.getProfile(),c.getCategory(),findingCount,
                        a==null?"NOT_STARTED":a.getStatus(),a==null?null:a.getSubmittedAt(),c.getCaseType(),a==null?0:a.getCurrentStage(),
                        a!=null && a.submitted()?c.getTopic():null,c.getDifficulty(),rateFor(c,a),pointsOf(c,a),
                        trackOf(c),groupOf(c),c.getOrigin(),c.getProvenanceType(),c.getPublishedAt(),fresh(c));
            }).filter(Objects::nonNull).toList();
        });
    }
    public CaseDetail detail(DoctorAccount d,Long caseId) {
        requireStudent(d);
        return tx.execute(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
            return detail(visible(d,caseId,a),a);
        });
    }
    public CaseDetail start(DoctorAccount d,Long caseId) {
        requireStudent(d);
        tx.executeWithoutResult(s -> visible(d,caseId,attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null)));
        ensureAttempt(caseId,d.getId());
        return detail(d,caseId);
    }
    public ExamMediaService.Preview preview(DoctorAccount d,Long caseId,String ref) {
        requireStudent(d);
        TrainingAttempt attempt=ensureAttemptForVisible(d,caseId);
        return tx.execute(s -> {
            TrainingCase c=cases.findById(caseId).orElseThrow(() -> new BusinessException(404,"案例不存在"));
            Source source=studentSources(c).stream().filter(x -> x.ref().equals(ref)).findFirst()
                    .orElseThrow(() -> new BusinessException(403,"该资料不属于本案例"));
            ExamMediaService.Preview preview;
            if(c.isStaged() || c.getMediaJson()!=null) {
                if(c.isStaged() && attempt.getCurrentStage()<StagedContracts.RESULT && !attempt.submitted()) throw new BusinessException(403,"请先完成上一阶段");
                preview=stagedMedia(c,source);
            } else {
                // Single-exam cases published before media copies existed still read the original attachment.
                ExamAttachment file=attachments.findById(source.attachmentId()).orElseThrow(() -> new BusinessException("案例原图已不可用，请联系教师"));
                if(!c.getSourceOrderId().equals(file.getOrderId()) || !file.isReady()) throw new BusinessException("案例原图已不可用，请联系教师");
                preview=media.preview(file,source.page());
            }
            // Written only after the image was actually produced; this event is what unlocks answering.
            events.save(new TrainingEvent(attempt.getId(),caseId,d.getId(),PREVIEWED,null,encode(Map.of("ref",ref)),null));
            return preview;
        });
    }
    public CaseDetail answer(DoctorAccount d,Long caseId,int index,AnswerInput input) {
        requireStudent(d);
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=visible(d,caseId,a);
            if(a.submitted()) throw new BusinessException("已提交，答案不能再修改");
            if(c.isStaged() && a.getCurrentStage()<StagedContracts.RESULT) throw new BusinessException(403,"请先完成上一阶段");
            List<Finding> findings=studentFindings(c);
            if(index<0 || index>=findings.size()) throw new BusinessException("所见条目不存在");
            if(input==null || !Set.of("ACCEPT","REJECT").contains(Objects.toString(input.decision(),"")))
                throw new BusinessException("请选择采纳或拒绝");
            List<String> reasons=input.reasons()==null?List.of():input.reasons().stream().distinct().toList();
            if(!REASONS.containsAll(reasons)) throw new BusinessException("理由编码无效");
            String note=input.note()==null?null:input.note().strip();
            if(note!=null && note.length()>200) throw new BusinessException("说明最多200字");
            List<String> refs=Objects.requireNonNullElse(findings.get(index).sourceRefs(),List.of());
            if(!refs.isEmpty() && Collections.disjoint(refs,previewedRefs(a.getId()))) throw new BusinessException("请先查看原图");
            TrainingAnswer row=answers.findByAttemptIdAndFindingIndex(a.getId(),index).orElseGet(() -> new TrainingAnswer(a.getId(),index));
            row.answer(input.decision(),encode(reasons),note==null||note.isEmpty()?null:note);
            answers.save(row);
            events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"ANSWER_SAVED",index,
                    encode(Map.of("decision",input.decision(),"reasons",reasons)),null));
        });
        return detail(d,caseId);
    }
    public CaseDetail submit(DoctorAccount d,Long caseId) {
        requireStudent(d);
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=visible(d,caseId,a);
            if(a.submitted()) throw new BusinessException("已提交，不能重复提交");
            if(c.hasStages()) throw new BusinessException("分阶段案例请逐阶段提交");
            requireFindingsComplete(a,c);
            a.submit(findingRate(c,a));
            events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"SUBMITTED",null,null,null));
        });
        return detail(d,caseId);
    }
    public void event(DoctorAccount d,Long caseId,EventInput input) {
        requireStudent(d);
        if(input==null || !CLIENT_EVENTS.contains(Objects.toString(input.type(),""))) throw new BusinessException("事件类型无效");
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
            TrainingCase c=visible(d,caseId,a);
            if(input.findingIndex()!=null && (input.findingIndex()<0 || input.findingIndex()>=studentFindings(c).size()))
                throw new BusinessException("所见条目不存在");
            String payload=input.payload()==null?null:encode(input.payload());
            if(payload!=null && payload.length()>2000) throw new BusinessException("事件内容过长");
            events.save(new TrainingEvent(a==null?null:a.getId(),caseId,d.getId(),input.type(),input.findingIndex(),payload,clientTime(input.clientTime())));
        });
    }

    // ---------- student: staged cases ----------

    public StagedDetail stagedDetail(DoctorAccount d,Long caseId) {
        requireStudent(d);
        return tx.execute(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
            return stagedDetail(stagedVisible(d,caseId,a),a);
        });
    }
    public StagedDetail startStaged(DoctorAccount d,Long caseId) {
        requireStudent(d);
        tx.executeWithoutResult(s -> stagedVisible(d,caseId,attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null)));
        ensureAttempt(caseId,d.getId());
        return stagedDetail(d,caseId);
    }
    /** Draft answer of the current stage. Stage 3 findings are saved one by one through {@link #answer}. */
    public StagedDetail saveStage(DoctorAccount d,Long caseId,int stageNo,JsonNode body) {
        requireStudent(d);
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=stagedVisible(d,caseId,a);
            TrainingCaseStage stage=openStage(c,a,stageNo);
            if(scriptOf(stage)!=null) throw new BusinessException("本题请逐步作答");
            TrainingStageAnswer row=stageAnswers.findByAttemptIdAndStageNo(a.getId(),stageNo).orElseGet(() -> new TrainingStageAnswer(a.getId(),stageNo));
            Object clean=cleanAnswer(stage,body);
            // The asked list is server-owned: a draft save only changes the impression.
            if(clean instanceof ConsultAnswer x) clean=new ConsultAnswer(x.impression(),askedOf(row));
            row.save(encode(clean));
            stageAnswers.save(row);
        });
        return stagedDetail(d,caseId);
    }
    /**
     * Stage 1 active questioning: records that the student asked one question, which reveals only its answer.
     * Asking again is a no-op. Each first ask is logged as a QUESTION_ASKED event for research export.
     */
    public StagedDetail askQuestion(DoctorAccount d,Long caseId,String questionId) {
        requireStudent(d);
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=stagedVisible(d,caseId,a);
            TrainingCaseStage stage=openStage(c,a,StagedContracts.CONSULT);
            markAsked(a,decode(stage.getContentJson(),new TypeReference<ConsultContent>(){}),questionId,null);
        });
        return stagedDetail(d,caseId);
    }
    /**
     * Inside a transaction on the locked attempt: adds one preset question to the server-owned asked list.
     * via is null for the question list and "FREE" for a free-text question matched by the AI. False when already asked.
     */
    boolean markAsked(TrainingAttempt a,ConsultContent content,String questionId,String via) {
        ConsultQuestion q=!content.interactive()?null:content.questions().stream().filter(x -> x.id().equals(questionId)).findFirst().orElse(null);
        if(q==null) throw new BusinessException("问题不存在");
        TrainingStageAnswer row=stageAnswers.findByAttemptIdAndStageNo(a.getId(),StagedContracts.CONSULT)
                .orElseGet(() -> new TrainingStageAnswer(a.getId(),StagedContracts.CONSULT));
        ConsultAnswer old=row.getAnswerJson()==null?new ConsultAnswer(null):decode(row.getAnswerJson(),new TypeReference<ConsultAnswer>(){});
        List<String> asked=new ArrayList<>(Objects.requireNonNullElse(old.asked(),List.<String>of()));
        if(asked.contains(questionId)) return false;
        if(!q.unlocked(asked)) throw new BusinessException("请先问相关问题");
        asked.add(questionId);
        row.save(encode(new ConsultAnswer(old.impression(),asked)));
        stageAnswers.save(row);
        events.save(new TrainingEvent(a.getId(),a.getCaseId(),a.getStudentId(),"QUESTION_ASKED",null,
                encode(via==null?Map.of("question",questionId):Map.of("question",questionId,"via",via)),null));
        return true;
    }
    /**
     * Scripted lab reading: answers the next unanswered node. Steps cannot be skipped or changed once answered; the
     * returned view carries the feedback and the result blocks this choice revealed.
     */
    public StagedDetail stepLabReading(DoctorAccount d,Long caseId,StepChoice input) {
        requireStudent(d);
        if(input==null || input.node()==null) throw new BusinessException("请求内容为空");
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=stagedVisible(d,caseId,a);
            if(!c.isLabReading()) throw new BusinessException("该案例不是检验判读题");
            TrainingCaseStage stage=openStage(c,a,LAB_STAGE);
            LabScript script=scriptOf(stage);
            if(script==null) throw new BusinessException("本题不是分步作答");
            TrainingStageAnswer row=stageAnswers.findByAttemptIdAndStageNo(a.getId(),LAB_STAGE).orElseGet(() -> new TrainingStageAnswer(a.getId(),LAB_STAGE));
            ReadingAnswer old=row.getAnswerJson()==null?new ReadingAnswer(List.of()):decode(row.getAnswerJson(),new TypeReference<ReadingAnswer>(){});
            List<StepChoice> steps=new ArrayList<>(LabScripts.steps(old));
            if(steps.size()>=script.nodes().size()) throw new BusinessException("所有步骤已完成，请提交");
            LabNode next=script.nodes().get(steps.size());
            if(!next.id().equals(input.node())) throw new BusinessException(steps.stream().anyMatch(x -> x.node().equals(input.node()))?"该步骤已作答，不能修改":"请按顺序作答");
            int metrics=labTotal(decode(stage.getContentJson(),new TypeReference<ReadingContent>(){}).labs());
            StepChoice clean=LabScripts.clean(next,input,metrics);
            steps.add(clean);
            row.save(encode(new ReadingAnswer(steps)));
            stageAnswers.save(row);
            events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"STEP_ANSWERED",null,encode(Map.of("node",next.id())),null));
        });
        return stagedDetail(d,caseId);
    }
    /** The step script of a LAB stage, or null for the legacy per-metric reading and all other stages. */
    LabScript scriptOf(TrainingCaseStage stage) {
        if(!StagedContracts.LAB.equals(stage.getStageType()) || stage.getKeyJson()==null) return null;
        return decode(stage.getKeyJson(),new TypeReference<ReadingKey>(){}).script();
    }
    /** A real-case stage 1 answer has three labeled parts, each with at least two characters. */
    static void requireRealImpression(String text) {
        requireImpressionPart(text, "首要诊断");
        requireImpressionPart(text, "鉴别诊断");
        requireImpressionPart(text, "下一步");
    }

    private static void requireImpressionPart(String text, String label) {
        if (impressionPart(text, label).length() < 2) throw new BusinessException("请填写" + label + "，至少 2 个字");
    }

    static String impressionPart(String text, String label) {
        if (text == null) return "";
        StringBuilder value = null;
        for (String line : text.split("\\R")) {
            String trimmed = line.strip();
            boolean heading = List.of("首要诊断", "鉴别诊断", "下一步").stream()
                    .anyMatch(part -> trimmed.startsWith(part + "：") || trimmed.startsWith(part + ":"));
            if (heading) {
                if (value != null) break;
                if (trimmed.startsWith(label + "：") || trimmed.startsWith(label + ":")) {
                    value = new StringBuilder(trimmed.substring(label.length() + 1));
                }
            } else if (value != null) {
                value.append('\n').append(line);
            }
        }
        return value == null ? "" : value.toString().strip();
    }

    /** Locks the stage, scores it, reveals its key and opens the next stage. Submitting stage 3 finishes the attempt. */
    public StagedDetail submitStage(DoctorAccount d,Long caseId,int stageNo) {
        requireStudent(d);
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=stagedVisible(d,caseId,a);
            TrainingCaseStage stage=openStage(c,a,stageNo);
            TrainingStageAnswer row=stageAnswers.findByAttemptIdAndStageNo(a.getId(),stageNo).orElseGet(() -> new TrainingStageAnswer(a.getId(),stageNo));
            Object score=switch(stage.getStageType()) {
                case "CONSULT" -> {
                    ConsultAnswer x=row.getAnswerJson()==null?new ConsultAnswer(null):decode(row.getAnswerJson(),new TypeReference<ConsultAnswer>(){});
                    if(x.impression()==null || x.impression().isBlank()) throw new BusinessException("请先写下初步判断");
                    if("AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) requireRealImpression(x.impression());
                    ConsultContent content=decode(stage.getContentJson(),new TypeReference<ConsultContent>(){});
                    // Authorized real cases are presented as a complete consented transcript. They still require
                    // synthesis, but asking preset questions is not part of their scoring path.
                    if(!content.interactive() || "AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) yield null;
                    if(Objects.requireNonNullElse(x.asked(),List.<String>of()).isEmpty()) throw new BusinessException("请先向患者问诊或查体，至少选择一项");
                    yield scoreConsult(content,decode(stage.getKeyJson(),new TypeReference<ConsultKey>(){}),x);
                }
                case "ORDER" -> {
                    OrderAnswer x=decode(row.getAnswerJson(),new TypeReference<OrderAnswer>(){});
                    if(x.picks()==null || x.picks().isEmpty()) throw new BusinessException("请至少选择一项检查或检验");
                    yield scoreOrder(decode(stage.getKeyJson(),new TypeReference<OrderKey>(){}),x);
                }
                case "RESULT" -> {
                    if (usesResultSynthesis(c)) {
                        ResultAnswer x=row.getAnswerJson()==null?new ResultAnswer(List.of()):decode(row.getAnswerJson(),new TypeReference<ResultAnswer>(){});
                        if(x.summary()==null || x.summary().strip().length()<20) throw new BusinessException("请结合检查数值和初步判断填写综合总结，至少 20 个字");
                        // Narrative clinical reasoning needs human review; it is never marked correct by an AI or a range comparison.
                        yield new ResultScore(0,0,0,0,"UNSCORABLE");
                    }
                    requireFindingsComplete(a,c);
                    ResultAnswer x=decode(row.getAnswerJson(),new TypeReference<ResultAnswer>(){});
                    ResultContent content=decode(stage.getContentJson(),new TypeReference<ResultContent>(){});
                    int labTotal=labTotal(content);
                    x=new ResultAnswer(Objects.requireNonNullElse(x.labs(),List.of()));
                    Set<Integer> judged=x.labs().stream().map(LabJudge::index).collect(Collectors.toSet());
                    for(int i=0;i<labTotal;i++) if(!judged.contains(i)) throw new BusinessException("还有第"+(i+1)+"项检验指标未判断");
                    yield scoreResult(c,a,decode(stage.getKeyJson(),new TypeReference<ResultKey>(){}),x,labTotal);
                }
                case StagedContracts.LAB -> {
                    LabScript script=scriptOf(stage);
                    if(script!=null) {
                        ReadingAnswer x=row.getAnswerJson()==null?new ReadingAnswer(List.of()):decode(row.getAnswerJson(),new TypeReference<ReadingAnswer>(){});
                        if(LabScripts.steps(x).size()<script.nodes().size()) throw new BusinessException("还有步骤未完成");
                        yield LabScripts.score(script,x);
                    }
                    ReadingContent content=decode(stage.getContentJson(),new TypeReference<ReadingContent>(){});
                    ResultAnswer x=row.getAnswerJson()==null?new ResultAnswer(List.of()):decode(row.getAnswerJson(),new TypeReference<ResultAnswer>(){});
                    List<LabJudge> judges=Objects.requireNonNullElse(x.labs(),List.<LabJudge>of());
                    int labTotal=labTotal(content.labs());
                    Set<Integer> judged=judges.stream().map(LabJudge::index).collect(Collectors.toSet());
                    for(int i=0;i<labTotal;i++) if(!judged.contains(i)) throw new BusinessException("还有第"+(i+1)+"项检验指标未判断");
                    yield new ResultScore(0,0,labTotal,labMatched(decode(stage.getKeyJson(),new TypeReference<ReadingKey>(){}).labs(),judges));
                }
                default -> throw new IllegalStateException(stage.getStageType());
            };
            row.submit(score==null?null:encode(score));
            stageAnswers.save(row);
            events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"STAGE_SUBMITTED",null,encode(Map.of("stage",stageNo)),null));
            if(learning!=null && usesResultSynthesis(c)) learning.freeze(d,caseId,stageNo);
            if(c.isLabReading()) {
                a.submit(score instanceof ReadingScore r?r.rate():resultRate((ResultScore)score));
                events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"SUBMITTED",null,null,null));
            } else if(stageNo>=StagedContracts.LAST) {
                a.submit(stagedRate(storedScore(a,StagedContracts.CONSULT,ConsultScore.class),
                        storedScore(a,StagedContracts.ORDER,OrderScore.class),(ResultScore)score));
                events.save(new TrainingEvent(a.getId(),caseId,d.getId(),"SUBMITTED",null,null,null));
            } else a.advance(stageNo+1);
        });
        return stagedDetail(d,caseId);
    }

    // ---------- teacher ----------

    public List<TrainingDraftSummary> teacherDrafts(DoctorAccount d) {
        requireTeacher(d);
        return cases.findDraftSummaries(d.getId());
    }

    public TeacherCase teacherCase(DoctorAccount d, Long id) {
        requireTeacher(d);
        return tx.execute(s -> {
            TrainingCase c = cases.findById(id).orElseThrow(() -> new BusinessException(404, "案例不存在"));
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能查看自己创建的案例");
            long submitted = attempts.findByCaseId(id).stream().filter(TrainingAttempt::submitted).count();
            return teacherView(c, submitted);
        });
    }

    public List<TeacherCase> teacherCases(DoctorAccount d) {
        requireTeacher(d);
        return tx.execute(s -> {
            Map<Long,Long> submitted=attempts.findAll().stream().filter(TrainingAttempt::submitted)
                    .collect(Collectors.groupingBy(TrainingAttempt::getCaseId,Collectors.counting()));
            return cases.findAllByOrderBySortOrderAscIdAsc().stream()
                    .filter(c -> Objects.equals(c.getCreatedBy(), d.getId()))
                    .map(c -> teacherView(c,submitted.getOrDefault(c.getId(),0L))).toList();
        });
    }

    public List<SourceVisitView> sourceVisits(DoctorAccount d, String keyword, LocalDate from, LocalDate to, int page, int size) {
        return sourceVisits(d,keyword,from,to,page,size,"ALL");
    }
    public List<SourceVisitView> sourceVisits(DoctorAccount d,String keyword,LocalDate from,LocalDate to,int page,int size,String completion) {
        requireOutpatientTeacher(d);
        if(!Set.of("ALL","READY","MISSING").contains(completion)) throw new BusinessException("流程完成状态无效");
        if(from!=null && to!=null && from.isAfter(to)) throw new BusinessException("就诊起始日不能晚于结束日");
        Long linkedDoctorId = d.getLinkedDoctor() == null ? null : d.getLinkedDoctor().getId();
        return visits.sourceVisits(linkedDoctorId, keyword, from, to, page, size,completion).stream()
                .map(v -> new SourceVisitView(v.registrationId(), v.patientName(), v.age(), v.gender(), v.visitDate(), v.departmentName(), v.status(),
                        v.triageReady(), v.consultationReady(), v.examCount(), v.confirmedExamCount(), v.labCount(), v.completedLabCount(), v.missingStages(), v.ready())).toList();
    }

    public CaptureJobView startCapture(DoctorAccount d, CaptureRequest request) {
        requireOutpatientTeacher(d);
        if (request == null || request.registrationId() == null) throw new BusinessException("请选择已完成的挂号记录");
        Long linkedDoctorId = d.getLinkedDoctor().getId();
        if (!visits.ownsCompletedVisit(linkedDoctorId, request.registrationId()))
            throw new BusinessException(403, "只能选择自己负责且已完成的挂号记录");
        SourceVisitView source = visits.sourceVisit(linkedDoctorId, request.registrationId()).map(v -> new SourceVisitView(v.registrationId(), v.patientName(), v.age(), v.gender(), v.visitDate(), v.departmentName(), v.status(),
                        v.triageReady(), v.consultationReady(), v.examCount(), v.confirmedExamCount(), v.labCount(), v.completedLabCount(), v.missingStages(), v.ready()))
                .orElseThrow(() -> new BusinessException(403, "只能选择自己负责且已完成的挂号记录"));
        if (!source.ready()) throw new BusinessException("该次就诊尚缺少：" + String.join("、", source.missingStages()));
        Set<String> reusable = Set.of(TrainingCaptureJob.QUEUED, TrainingCaptureJob.COLLECTING, TrainingCaptureJob.REDACTING,
                TrainingCaptureJob.AI_PROCESSING, TrainingCaptureJob.READY_FOR_REVIEW);
        TrainingCaptureJob job;
        synchronized (captureMutex) {
            job = tx.execute(s -> {
                if (!visits.lockCompletedVisit(linkedDoctorId, request.registrationId()))
                    throw new BusinessException(403,"只能选择自己负责且已完成的挂号记录");
                return captureJobs.findFirstByRegistrationIdAndDoctorAccountIdAndStatusInOrderByIdDesc(request.registrationId(), d.getId(), reusable)
                        .orElseGet(() -> captureJobs.saveAndFlush(new TrainingCaptureJob(request.registrationId(), d.getId())));
            });
        }
        if (TrainingCaptureJob.QUEUED.equals(job.getStatus())) captureWorkers.submit(() -> processCapture(job.getId(), d.getId(), request.registrationId()));
        return captureView(job.getId(), d.getId());
    }

    public CaptureJobView capture(DoctorAccount d, Long jobId) {
        requireOutpatientTeacher(d);
        return captureView(jobId, d.getId());
    }

    /**
     * Looks up the latest capture task for one completed visit.  This is used
     * by the medical-history page when the doctor returns to a record after
     * starting a capture in another view.  The visit ownership check remains
     * the security boundary; the response is the same metadata-only view as
     * the normal job-status endpoint and never includes patient content.
     */
    public CaptureJobView captureForRegistration(DoctorAccount d, Long registrationId) {
        requireOutpatientTeacher(d);
        if (registrationId == null) throw new BusinessException("挂号记录不能为空");
        Long linkedDoctorId = d.getLinkedDoctor() == null ? null : d.getLinkedDoctor().getId();
        if (!visits.ownsCompletedVisit(linkedDoctorId, registrationId)) {
            throw new BusinessException(403, "只能查看自己负责且已完成挂号的实训任务");
        }
        return tx.execute(s -> captureJobs
                .findFirstByRegistrationIdAndDoctorAccountIdOrderByIdDesc(registrationId, d.getId())
                .map(job -> captureView(job.getId(), d.getId()))
                .orElse(null));
    }

    public CaptureJobView retryCapture(DoctorAccount d, Long jobId) {
        requireOutpatientTeacher(d);
        TrainingCaptureJob snapshot = tx.execute(s -> captureJobs.findByIdAndDoctorAccountId(jobId, d.getId()).orElseThrow(() -> new BusinessException(404, "采集任务不存在")));
        TrainingCaptureJob job;
        synchronized(captureMutex) {
            job = tx.execute(s -> {
                if (!visits.lockCompletedVisit(d.getLinkedDoctor().getId(), snapshot.getRegistrationId()))
                    throw new BusinessException(403,"原挂号记录已不再属于当前门诊医生或未完成");
                TrainingCaptureJob current = captureJobs.findByIdAndDoctorAccountId(jobId,d.getId()).orElseThrow(() -> new BusinessException(404,"采集任务不存在"));
                if(!TrainingCaptureJob.FAILED.equals(current.getStatus())) throw new BusinessException("只有失败任务可以重试");
                var running = captureJobs.findFirstByRegistrationIdAndDoctorAccountIdAndStatusInOrderByIdDesc(current.getRegistrationId(),d.getId(),
                        Set.of(TrainingCaptureJob.QUEUED,TrainingCaptureJob.COLLECTING,TrainingCaptureJob.REDACTING,TrainingCaptureJob.AI_PROCESSING,TrainingCaptureJob.READY_FOR_REVIEW));
                if(running.isPresent()) return running.get();
                captureEvents.deleteByJobId(jobId);
                current.queue();
                return current;
            });
        }
        if(TrainingCaptureJob.QUEUED.equals(job.getStatus())) captureWorkers.submit(() -> processCapture(job.getId(), d.getId(), job.getRegistrationId()));
        return captureView(job.getId(), d.getId());
    }

    private void processCapture(Long jobId, Long doctorAccountId, Long registrationId) {
        String failureStage = "就诊来源采集";
        List<Media> quarantineCopies=List.of();
        String workerToken = UUID.randomUUID().toString().replace("-", "");
        try {
            LocalDateTime lease = LocalDateTime.now().plusMinutes(30);
            if(!Boolean.TRUE.equals(tx.execute(s -> captureJobs.claimQueued(jobId, workerToken, lease)==1))) return;
            DoctorAccount doctor = tx.execute(s -> {
                DoctorAccount found = entityManager.find(DoctorAccount.class,doctorAccountId);
                requireOutpatientTeacher(found);
                if(!visits.ownsCompletedVisit(found.getLinkedDoctor().getId(),registrationId))
                    throw new BusinessException(403,"来源挂号归属或状态已变化");
                return found;
            });
            TrainingVisitReader.Visit visit = visits.read(registrationId);
            if (visit.triageSummary() == null || visit.triageSummary().isBlank())
                throw new BusinessException("该次就诊缺少 AI 分诊结果");
            if (visit.examOrders().isEmpty()) throw new BusinessException("该次就诊缺少影像检查");
            if (visit.labOrders().isEmpty()) throw new BusinessException("该次就诊缺少检验结果");
            updateCapture(jobId, workerToken, TrainingCaptureJob.REDACTING, "服务器隐私扫描与身份字段替换", 45);
            failureStage = "服务器隐私扫描";
            StagedCaseBuilder.Built sourceBuilt = builder.buildCapture(visit);
            quarantineCopies=sourceBuilt.media();
            // Do not persist the source snapshot as-is. The builder has to read
            // the live record, but every student-visible text field is redacted
            // before the staged case is written. The salted token set remains
            // attached so a later teacher edit can be scanned again.
            StagedCaseBuilder.Built built = redactBuilt(sourceBuilt, visit.identifiers());
            tx.executeWithoutResult(s -> captureJobs.findById(jobId).ifPresent(j -> j.linkPatient(visit.patientId())));
            String scrubbed = scrubSnapshot(visit, built);
            if(TrainingPrivacy.contains(built.privacy(),scrubbed) || TrainingPrivacy.unsafe(scrubbed) || containsForbiddenGeneratedReference(scrubbed))
                throw new BusinessException("服务器身份信息替换后仍未通过扫描");
            if(built.privacy().mediaIssues().stream().anyMatch(i -> !i.endsWith("MEDIA_REVIEW_REQUIRED")))
                throw new BusinessException("影像文字层隐私扫描未通过");
            String sourceHash = sha256(scrubbed);
            addCaptureEvent(jobId, "PATIENT_AI_TRIAGE", visit.triageSummary()==null?"MISSING":"READY", 1, "分诊摘要已关联", sourceHash);
            addCaptureEvent(jobId, "OFFLINE_REGISTRATION", "COMPLETED", 1, "已完成挂号", sourceHash);
            addCaptureEvent(jobId, "DOCTOR_CONSULTATION", "COMPLETED", 1, "已读取医生问诊记录", sourceHash);
            addCaptureEvent(jobId, "EXAM_ORDER", "COMPLETED", visit.examOrders().size(), "已读取检查开单", sourceHash);
            addCaptureEvent(jobId, "EXAM_CONFIRMED", "COMPLETED", built.result().exams().size(), "已读取确认影像所见", sourceHash);
            addCaptureEvent(jobId, "LAB_ORDER", "COMPLETED", visit.labOrders().size(), "已读取检验开单", sourceHash);
            addCaptureEvent(jobId, "LAB_COMPLETED", "COMPLETED", built.result().labs().size(), "已读取完成检验", sourceHash);
            updateCapture(jobId, workerToken, TrainingCaptureJob.AI_PROCESSING, "AI 教学化脱敏重写", 70);
            failureStage = "AI 脱敏重写与输出复核";
            String safeTriage = scrub(visit.identifiers(), visit.triageSummary());
            var aiRequest = new com.cloudbrain.common.training.TrainingDeidentifyContracts.Request(
                    "真实就诊教学病例", safeTriage, scrub(visit.identifiers(), visit.consult().chiefComplaint()),
                    visit.examOrders().stream().map(TrainingVisitReader.OrderRef::itemName).map(x -> scrub(visit.identifiers(), x)).toList(),
                    visit.labOrders().stream().map(TrainingVisitReader.LabRef::itemName).map(x -> scrub(visit.identifiers(), x)).toList(),
                    encode(resultSnapshot(built.result())), scrubbed);
            String requestJson=encode(aiRequest);
            if(TrainingPrivacy.contains(built.privacy(),requestJson) || TrainingPrivacy.unsafe(requestJson) || containsForbiddenGeneratedReference(requestJson))
                throw new BusinessException("AI 输入未通过隐私扫描");
            com.cloudbrain.common.training.TrainingDeidentifyContracts.Result draft;
            String reviewSummary;
            String title;
            try {
                draft = ai.deidentifyTraining(aiRequest);
                com.cloudbrain.common.training.TrainingDeidentifyContracts.requireComplete(draft);
                String aiOutput = String.join(" ", Objects.toString(draft.sanitizedTitle(),""),
                        Objects.toString(draft.triageSummary(),""), Objects.toString(draft.consultation(),""),
                        Objects.toString(draft.sceneNotes(),""), Objects.toString(draft.reports(),""),
                        String.join(" ", Objects.requireNonNullElse(draft.reviewPrompts(), List.of())));
                if (TrainingPrivacy.contains(built.privacy(), aiOutput) || TrainingPrivacy.unsafe(aiOutput) || containsForbiddenGeneratedReference(aiOutput))
                    throw new BusinessException("AI 脱敏结果仍包含身份信息或内部来源标识");
                // The deterministic clinical values and flags are kept in the
                // source stages. Reject a rewrite that introduces a new number;
                // qualitative medical wording is still reviewed by the doctor.
                Set<String> sourceNumbers=numbersIn(requestJson);
                if(!sourceNumbers.containsAll(numbersIn(String.join(" ",draft.consultation(),draft.reports(),draft.triageSummary()))))
                    throw new BusinessException("AI 脱敏结果包含来源中没有的数值");
                String clinicalFidelitySource = clinicalFidelitySource(built.result(), safeTriage,
                        scrub(visit.identifiers(), visit.consult().chiefComplaint()));
                validateDeidentifiedFidelity(clinicalFidelitySource, String.join(" ", draft.sanitizedTitle(), draft.triageSummary(),
                        draft.consultation(), draft.sceneNotes(), draft.reports(), String.join(" ", Objects.requireNonNullElse(draft.reviewPrompts(), List.of()))));
                TrainingDeidentifyFidelity.validate(built.result(), built.resultKey(), draft);
                reviewSummary = "服务器扫描通过，AI 脱敏结果待教师复核";
                if (draft.reviewPrompts() != null && !draft.reviewPrompts().isEmpty()) {
                    String prompts = String.join("；", draft.reviewPrompts());
                    reviewSummary += "。AI 复核提示：" + (prompts.length() > 600 ? prompts.substring(0, 600) : prompts);
                }
                reviewSummary += "。自动关键字段校验（仅文本一致性检查）：" + fidelityDiffSummary(clinicalFidelitySource, String.join(" ",
                        draft.sanitizedTitle(), draft.triageSummary(), draft.consultation(), draft.sceneNotes(), draft.reports(),
                        String.join(" ", Objects.requireNonNullElse(draft.reviewPrompts(), List.of()))));
                title = draft.sanitizedTitle();
            } catch (RuntimeException ignored) {
                // The server-side redaction already passed. Keep the server-scrubbed
                // draft instead of failing the whole job; the teacher reviews it.
                draft = null;
                reviewSummary = "AI 教学化改写未通过校验，已保留服务器脱敏原文，请教师人工复核后再发布";
                title = "教学病例草稿";
            }
            addCaptureEvent(jobId, "DEIDENTIFICATION", "COMPLETED", 1, reviewSummary);
            String code = "REAL-" + jobId;
            failureStage = "保存脱敏草稿";
            final String caseTitle = title;
            final com.cloudbrain.common.training.TrainingDeidentifyContracts.Result deidentifyDraft = draft;
            // Case creation, the teaching rewrite and completion of the job are
            // atomic. A retry cannot be stranded behind a half-created REAL id.
            tx.executeWithoutResult(s -> {
                TrainingCaptureJob lockedJob = captureJobs.lock(jobId).orElseThrow(() -> new BusinessException("采集任务不存在"));
                if (!lockedJob.ownedBy(workerToken))
                    throw new BusinessException("采集任务执行租约已失效，请重新发起");
                TeacherCase created = createStagedFromBuilt(doctor, new CreateStaged(registrationId, code,
                        caseTitle, "ABNORMAL", "AUTHORIZED_DEIDENTIFIED", "已完成服务器脱敏，无需患者授权", null, 0, "GENERAL", null), built);
                if (deidentifyDraft != null) applyCaptureDeidentified(doctor, created.id(), deidentifyDraft);
                TrainingCase captured=lockCase(created.id());
                captured.captured(jobId, deidentifyDraft == null ? null : encode(deidentifyDraft));
                lockedJob.ready(created.id(), sourceHash, timelineJson(jobId));
            });
        } catch (Exception e) {
            builder.discardQuarantine(quarantineCopies);
            if (!(e instanceof BusinessException)) {
                log.warn("training capture job {} failed with {}", jobId, e.getClass().getName());
            }
            // Exception text can include SQL, raw clinical text or object keys.
            // Store only a controlled phase-level reason for the front end.
            String reason = controlledCaptureFailure(failureStage, e);
            tx.executeWithoutResult(s -> captureJobs.findById(jobId).filter(j -> Objects.equals(j.getWorkerToken(), workerToken)).ifPresent(j -> j.fail(reason)));
        }
    }

    /** Keep capture failures actionable without persisting model output, patient text, SQL, or object keys. */
    String controlledCaptureFailure(String stage, Exception error) {
        String detail = error instanceof BusinessException ? Objects.toString(error.getMessage(), "") : "";
        String hint = switch (detail) {
            case "AI 脱敏结果无效，请由教师手工复核", "AI 脱敏结果不完整",
                    "AI 脱敏结果结构或长度无效", "AI 脱敏复核提示不完整" -> "AI 输出结构未通过校验";
            case "AI 脱敏结果仍包含身份信息或内部来源标识", "AI 输入未通过隐私扫描",
                    "服务器身份信息替换后仍未通过扫描" -> "隐私扫描未通过";
            case "AI 脱敏结果包含来源中没有的数值" -> "AI 输出包含来源中没有的数值";
            case "AI 脱敏结果未保留否定关系" -> "AI 输出未保留否定关系";
            default -> detail.startsWith("AI 脱敏结果关键字段关系未保留") ? "AI 输出关键字段关系未保留"
                    : detail.startsWith("AI 脱敏结果新增了") ? "AI 输出新增了来源没有的内容"
                    : detail.startsWith("AI 脱敏结果未保留") ? "AI 输出关键事实未保留"
                    : "";
        };
        return stage + "失败" + (hint.isBlank() ? "或超时" : "：" + hint)
                + "，未生成可发布内容；请检查来源完整性和 AI 服务后重试";
    }

    private Set<String> numbersIn(String text) {
        Set<String> out=new HashSet<>();
        var matcher=java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])\\d+(?:\\.\\d+)?").matcher(Objects.toString(text,""));
        while(matcher.find()) out.add(matcher.group());
        return out;
    }

    /**
     * Validate facts that an AI rewrite is required to preserve.  This runs on
     * the source snapshot and the generated prose, after the privacy scan.  It
     * deliberately checks only deterministic clinical facts; wording and
     * teaching tone remain editable by a doctor.
     */
    static void validateDeidentifiedFidelity(String source, String output) {
        String src = Objects.toString(source, "");
        String out = Objects.toString(output, "");
        requireFactMultiset(src, out, UNIT_PATTERN, "单位");
        requireFactMultiset(src, out, NUMBER_PATTERN, "数值");
        requireFactMultiset(src, out, NUMBER_UNIT_PAIR_PATTERN, "数值和单位关系");
        requireFactMultiset(src, out, ABNORMAL_PATTERN, "异常标记");
        // Negation can be rewritten ("未见" -> "无"), therefore compare its
        // semantic count instead of requiring the exact wording.
        if (negationCount(out) < negationCount(src))
            throw new BusinessException("AI 脱敏结果未保留否定关系");

        // A rewrite may not introduce a new date/time, diagnosis assertion, or
        // evidence relationship. Existing source wording is allowed and can be
        // rearranged by the teaching editor.
        if (matches(out, DATE_PATTERN).size() > matches(src, DATE_PATTERN).size())
            throw new BusinessException("AI 脱敏结果新增了时间或日期");
        if (matches(out, DIAGNOSIS_ASSERTION_PATTERN).size() > matches(src, DIAGNOSIS_ASSERTION_PATTERN).size())
            throw new BusinessException("AI 脱敏结果新增了诊断性结论");
        if (matches(out, EVIDENCE_RELATION_PATTERN).size() > matches(src, EVIDENCE_RELATION_PATTERN).size())
            throw new BusinessException("AI 脱敏结果新增了未经来源支持的证据关系");
    }

    private static final java.util.regex.Pattern UNIT_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?:mg\\s*/\\s*dl|g\\s*/\\s*dl|g\\s*/\\s*l|mmol\\s*/\\s*l|mol\\s*/\\s*l|umol\\s*/\\s*l|μmol\\s*/\\s*l|ng\\s*/\\s*ml|pg\\s*/\\s*ml|mmhg|kpa|bpm|mg|mmol|umol|μmol|ml|cm|mm|%|℃|°c)");
    private static final java.util.regex.Pattern NUMBER_PATTERN = java.util.regex.Pattern.compile(
            "(?<![A-Za-z0-9_])[-+]?\\d+(?:\\.\\d+)?(?![A-Za-z0-9_])");
    private static final java.util.regex.Pattern NUMBER_UNIT_PAIR_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)([-+]?\\d+(?:\\.\\d+)?)(?:\\s*[×x*]\\s*\\d+(?:\\^\\d+)?)?\\s*(mg\\s*/\\s*dl|g\\s*/\\s*dl|g\\s*/\\s*l|mmol\\s*/\\s*l|mol\\s*/\\s*l|umol\\s*/\\s*l|μmol\\s*/\\s*l|ng\\s*/\\s*ml|pg\\s*/\\s*ml|mmhg|kpa|bpm|mg|mmol|umol|μmol|ml|cm|mm|%|℃|°c)");
    private static final java.util.regex.Pattern ABNORMAL_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?<![\\p{L}])(?:HIGH|LOW|NORMAL|ABNORMAL|高值|低值|正常|异常|升高|降低|阳性|阴性|危急|↑|↓)(?![\\p{L}])");
    private static final java.util.regex.Pattern NEGATION_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?:未见|未发现|无|否认|不伴|未提示|阴性|negative|no evidence|without)");
    private static final java.util.regex.Pattern DATE_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?:\\b20\\d{2}[-/.年]\\d{1,2}(?:[-/.月]\\d{1,2}日?)?|\\b\\d{1,2}:\\d{2}(?::\\d{2})?|\\b\\d{1,2}日(?:前|后))");
    private static final java.util.regex.Pattern DIAGNOSIS_ASSERTION_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?:诊断为|确诊|初步诊断|考虑(?:为)?|疑似|符合(?:.*?诊断)?|diagnos(?:is|ed)|consistent with)");
    private static final java.util.regex.Pattern EVIDENCE_RELATION_PATTERN = java.util.regex.Pattern.compile(
            "(?iu)(?:依据|基于|来源显示|影像显示|检验显示|结果显示|提示|支持|证明|因此|因而|evidence shows|supports?)");

    private static void requireFactMultiset(String source, String output, java.util.regex.Pattern pattern, String label) {
        Map<String, Integer> expected = counts(source, pattern);
        Map<String, Integer> actual = counts(output, pattern);
        for (Map.Entry<String, Integer> e : expected.entrySet()) {
            if (actual.getOrDefault(e.getKey(), 0) < e.getValue())
                throw new BusinessException("AI 脱敏结果未保留" + label + "：" + e.getKey());
        }
    }

    private static Map<String, Integer> counts(String text, java.util.regex.Pattern pattern) {
        Map<String, Integer> out = new LinkedHashMap<>();
        var m = pattern.matcher(Objects.toString(text, ""));
        while (m.find()) out.merge(m.group().strip().toLowerCase(Locale.ROOT), 1, Integer::sum);
        return out;
    }

    private static int negationCount(String text) {
        var m = NEGATION_PATTERN.matcher(Objects.toString(text, "")); int count = 0;
        while (m.find()) count++;
        return count;
    }

    private static List<String> matches(String text, java.util.regex.Pattern pattern) {
        List<String> out = new ArrayList<>(); var m = pattern.matcher(Objects.toString(text, ""));
        while (m.find()) out.add(m.group());
        return out;
    }

    private static String fidelityDiffSummary(String source, String output) {
        return "数值" + counts(source, NUMBER_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "→" + counts(output, NUMBER_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "，单位" + counts(source, UNIT_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "→" + counts(output, UNIT_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "，异常标记" + counts(source, ABNORMAL_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "→" + counts(output, ABNORMAL_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "，否定词" + counts(source, NEGATION_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "→" + counts(output, NEGATION_PATTERN).values().stream().mapToInt(Integer::intValue).sum()
                + "；诊断、时间、证据关系未新增";
    }

    /** Extract only clinical value-bearing fields for the fidelity comparison.
     * Structural indexes, option codes and display labels are intentionally
     * excluded so an editor is free to reword or reorder them. */
    private String clinicalFidelitySource(ResultContent result, String triage, String complaint) {
        StringBuilder out = new StringBuilder(Objects.toString(triage, ""))
                .append(' ').append(Objects.toString(complaint, ""));
        for (ExamBlock exam : Objects.requireNonNullElse(result == null ? null : result.exams(), List.<ExamBlock>of())) {
            for (Finding finding : Objects.requireNonNullElse(exam.findings(), List.<Finding>of())) {
                out.append(' ').append(Objects.toString(finding.measurement(), ""))
                        .append(' ').append(Objects.toString(finding.description(), ""));
            }
        }
        for (LabBlock lab : Objects.requireNonNullElse(result == null ? null : result.labs(), List.<LabBlock>of())) {
            for (LabMetric metric : Objects.requireNonNullElse(lab.metrics(), List.<LabMetric>of())) {
                out.append(' ').append(Objects.toString(metric.value(), ""))
                        .append(' ').append(Objects.toString(metric.unit(), ""))
                        .append(' ').append(Objects.toString(metric.reference(), ""));
            }
        }
        return out.toString();
    }

    private String scrubSnapshot(TrainingVisitReader.Visit visit, StagedCaseBuilder.Built built) {
        // Build an allowlist rather than serializing the complete clinical DTO.
        // In particular lesion IDs, option IDs, attachment references and
        // storage locations cannot enter a prompt through future DTO fields.
        return encode(obj("triage",scrub(visit.identifiers(),visit.triageSummary()),"consult",built.consult(),
                "impression",built.consultKey().impression(),
                "orders",built.order().options().stream().map(o -> obj("kind",o.kind(),"name",o.name(),"category",o.category())).toList(),
                "result",resultSnapshot(built.result()),
                "labFlags",built.resultKey().labs().stream().map(l -> obj("index",l.index(),"flag",l.expected())).toList()));
    }
    private StagedCaseBuilder.Built redactBuilt(StagedCaseBuilder.Built b, TrainingVisitReader.Identifiers ids) {
        ConsultContent c = b.consult();
        ConsultContent consult = c == null ? null : new ConsultContent(c.age(), redact(ids, c.gender()), redact(ids, c.allergyHistory()),
                redact(ids, c.chiefComplaint()), redact(ids, c.presentIllness()), redact(ids, c.pastHistory()),
                redact(ids, c.physicalExam()), redactQuestions(b.consult() == null ? null : c.questions(), ids), redact(ids, c.triageSummary()));
        ConsultKey ck = b.consultKey();
        ConsultKey consultKey = ck == null ? null : new ConsultKey(redact(ids, ck.impression()), redact(ids, ck.note()),
                ck.keyQuestions());
        OrderContent oc = b.order();
        OrderContent order = oc == null ? null : new OrderContent(Objects.requireNonNullElse(oc.options(), List.<OrderOption>of()).stream()
                .map(o -> new OrderOption(o.code(), redact(ids, o.kind()), redact(ids, o.name()), redact(ids, o.category()))).toList());
        OrderKey ok = b.orderKey();
        OrderKey orderKey = ok == null ? null : new OrderKey(Objects.requireNonNullElse(ok.items(), List.<OrderKeyItem>of()).stream()
                .map(i -> new OrderKeyItem(i.code(), redact(ids, i.level()), redact(ids, i.reason()))).toList(), redact(ids, ok.note()));
        ResultContent rc = b.result();
        ResultContent result = rc == null ? null : new ResultContent(
                Objects.requireNonNullElse(rc.exams(), List.<ExamBlock>of()).stream().map(e -> new ExamBlock(redact(ids, e.itemName()), redact(ids, e.profile()), e.firstIndex(),
                        Objects.requireNonNullElse(e.sources(), List.<Source>of()).stream().map(s -> new Source(s.ref(), null, s.page(), redact(ids, s.purpose()), redact(ids, s.view()), redact(ids, s.organ()))).toList(),
                        redactFindings(e.findings(), ids), redactList(e.qualityIssues(), ids), redactList(e.missingInformation(), ids))).toList(),
                Objects.requireNonNullElse(rc.labs(), List.<LabBlock>of()).stream().map(l -> new LabBlock(redact(ids, l.itemName()),
                        Objects.requireNonNullElse(l.metrics(), List.<LabMetric>of()).stream().map(m -> new LabMetric(m.index(), redact(ids, m.name()), redact(ids, m.value()), redact(ids, m.unit()), redact(ids, m.reference()))).toList())).toList());
        ResultKey rk = b.resultKey();
        ResultKey resultKey = rk == null ? null : new ResultKey(rk.labs(), Objects.requireNonNullElse(rk.teacherFindings(), List.<TeacherExam>of()).stream()
                .map(e -> new TeacherExam(redact(ids, e.itemName()), redactFindings(e.findings(), ids))).toList(),redact(ids,rk.summary()),redact(ids,rk.rationale()));
        return new StagedCaseBuilder.Built(b.profile(), consult, consultKey, order, orderKey, result, resultKey,
                redactFindings(b.aiFindings(), ids), redactFindings(b.teacherFindings(), ids),
                Objects.requireNonNullElse(b.findingKey(), List.<AnswerKey>of()).stream().map(k -> new AnswerKey(k.findingIndex(), k.expected(), k.keyReasons(), redact(ids, k.note()))).toList(),
                b.media(), b.privacy(), b.patientId(), b.registrationId());
    }
    private List<ConsultQuestion> redactQuestions(List<ConsultQuestion> values, TrainingVisitReader.Identifiers ids) {
        return values == null ? null : values.stream().map(q -> new ConsultQuestion(q.id(), redact(ids, q.category()), redact(ids, q.prompt()), redact(ids, q.answer()), q.after())).toList();
    }
    private List<Finding> redactFindings(List<Finding> values, TrainingVisitReader.Identifiers ids) {
        return Objects.requireNonNullElse(values, List.<Finding>of()).stream().map(f -> {
            Lesion3d l = f.lesion3d();
            Lesion3d lesion = l == null ? null : new Lesion3d(null, redact(ids, l.organ()), redact(ids, l.side()), redact(ids, l.positionLabel()),
                    l.coordinates(), redact(ids, l.measurementText()), redact(ids, l.doctorNote()), redact(ids, l.source()), redact(ids, l.status()));
            return new Finding(redact(ids, f.structure()), redact(ids, f.status()), redact(ids, f.description()), redact(ids, f.measurement()), redact(ids, f.origin()),
                    f.sourceRefs(), redact(ids, f.limitation()), lesion);
        }).toList();
    }
    private List<String> redactList(List<String> values, TrainingVisitReader.Identifiers ids) {
        return Objects.requireNonNullElse(values, List.<String>of()).stream().map(v -> redact(ids, v)).toList();
    }
    private String redact(TrainingVisitReader.Identifiers ids, String value) { return TrainingPrivacy.redact(value, ids); }
    private String scrub(TrainingVisitReader.Identifiers ids, String value) { return TrainingPrivacy.redact(value, ids); }
    /** AI output must never reintroduce internal identifiers or object locations. */
    private boolean containsForbiddenGeneratedReference(String text) {
        if (text == null || text.isBlank()) return false;
        return java.util.regex.Pattern.compile(
                "(?i)(患者\\s*(?:id|编号)|挂号\\s*(?:号|编号)|订单\\s*(?:号|编号)|患者ID|订单ID|附件\\s*(?:路径|地址)|object[_ ]?key|(?:/|\\\\)(?:orders?|attachments?|uploads?|training|confirmed)(?:/|\\\\)|\\b(?:REG|EXO|LAB|ORDER)[-_][A-Z0-9-]{3,})")
                .matcher(text).find();
    }
    private String sha256(String value) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch(Exception e) { throw new IllegalStateException(e); } }
    private void updateCapture(Long id,String worker,String status,String stage,int progress){
        tx.executeWithoutResult(s -> {
            if (captureJobs.heartbeat(id, worker, LocalDateTime.now().plusMinutes(30)) != 1)
                throw new BusinessException("采集任务执行租约已失效，请重新发起");
            captureJobs.findById(id).ifPresent(j -> j.progress(status,stage,progress));
        });
    }
    private void addCaptureEvent(Long jobId,String type,String status,int count,String summary){ addCaptureEvent(jobId,type,status,count,summary,null); }
    private void addCaptureEvent(Long jobId,String type,String status,int count,String summary,String versionHash){
        tx.executeWithoutResult(s -> captureEvents.save(new TrainingCaptureEvent(jobId,type,status,count,versionHash,summary)));
    }
    private String timelineJson(Long jobId){ try { return json.writeValueAsString(captureEvents.findByJobIdOrderByIdAsc(jobId)); } catch(Exception e) { return "[]"; } }
    private CaptureJobView captureView(Long id, Long doctorId){
        TrainingCaptureJob job=tx.execute(s -> captureJobs.findByIdAndDoctorAccountId(id,doctorId).orElseThrow(() -> new BusinessException(404,"采集任务不存在")));
        List<CaptureEventView> events=captureEvents.findByJobIdOrderByIdAsc(id).stream().map(e -> new CaptureEventView(e.getEventType(),e.getStatus(),e.getSourceCount(),e.getVersionHash(),e.getSummary(),e.getCreatedAt())).toList();
        return new CaptureJobView(job.getId(),job.getRegistrationId(),job.getStatus(),job.getCurrentStage(),job.getProgress(),job.getFailureReason(),job.getCaseId(),job.getSourceVersionHash(),events,job.getCreatedAt(),job.getUpdatedAt());
    }
    /** Freezes one confirmed exam analysis into a DRAFT single-exam case. Images are copied before the transaction, as in {@link #createStaged}. */
    public TeacherCase createCase(DoctorAccount d,CreateCase input) {
        requireTeacher(d);
        if(input==null || input.orderId()==null || input.taskId()==null) throw new BusinessException("请选择已确认的检查任务");
        String code=Objects.toString(input.caseCode(),"").strip().toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z0-9-]{1,32}")) throw new BusinessException("案例编号只能用大写字母、数字和连字符，最多32位");
        String title=required(input.title(),128,"标题");
        String category=Objects.toString(input.category(),"");
        if(!CATEGORIES.contains(category)) throw new BusinessException("案例分类无效");
        String provenanceType=Objects.toString(input.provenanceType(),"");
        if(!StagedContracts.PROVENANCE_TYPES.contains(provenanceType)) throw new BusinessException("请选择数据来源类型");
        String provenance=required(input.provenance(),500,"来源与授权说明");
        String scenario=optional(input.scenarioId(),32,"场景编号");
        String derivation=optional(input.derivationNote(),500,"派生说明");
        String topic=topicOrNull(input.topic());
        ExamWorkflowService.TrainingSnapshot snap=workflow.trainingSnapshot(d,input.orderId(),input.taskId());
        if(snap.aiFindings()==null || snap.aiFindings().isEmpty()) throw new BusinessException("AI 没有输出所见，不能作为实训案例");
        if(tx.execute(s -> cases.existsByCaseCode(code))) throw new BusinessException("案例编号已存在");
        StagedCaseBuilder.ExamBuilt frozen=builder.buildExam(snap);
        return tx.execute(s -> {
            if(cases.existsByCaseCode(code)) throw new BusinessException("案例编号已存在");
            TrainingCase c=new TrainingCase(code,title,snap.profile(),category,scenario,snap.orderId(),snap.taskId(),snap.version(),
                    encode(frozen.sources()),encode(frozen.aiFindings()),encode(new Quality(snap.qualityIssues(),snap.missingInformation())),
                    encode(frozen.teacherFindings()),provenance,derivation,input.sortOrder()==null?0:input.sortOrder(),d.getId());
            c.examFindings(provenanceType,encode(frozen.media()),frozen.privacy()==null?null:encode(frozen.privacy()));
            c.consentTarget(snap.patientId(),snap.registrationId(),snap.orderId(),snap.taskId());
            c.challenge(topic,null,null);
            String track=trackOf(c);
            c.placement(track,input.group()==null || input.group().isBlank()?defaultGroup(track,snap.profile()):requireGroup(track,input.group()));
            return teacherView(cases.saveAndFlush(c),0);
        });
    }
    public TeacherCase updateCase(DoctorAccount d,Long id,UpdateCase input) {
        requireTeacher(d);
        if(input==null) throw new BusinessException("请求内容为空");
        return tx.execute(s -> {
            TrainingCase c=lockCase(id);
            if(!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403,"只能操作自己创建的案例");
            if(c.isCapturedVisit() && input.provenanceType()!=null
                    && !"AUTHORIZED_DEIDENTIFIED".equals(input.provenanceType())
                    && !input.provenanceType().equals(c.getProvenanceType()))
                throw new BusinessException("真实采集病例不能改成其他数据来源");
            if(c.isCapturedVisit() && input.origin()!=null && !"TEACHER".equals(input.origin()))
                throw new BusinessException("真实采集病例必须保持教师来源");
            if ("AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()) && !"DRAFT".equals(c.getStatus())) {
                boolean retireOnly = "PUBLISHED".equals(c.getStatus()) && "RETIRED".equals(input.status()) && !hasCaseEdits(input);
                if (!retireOnly) throw new BusinessException("真实脱敏案例发布后内容已冻结，请下线后创建新版本并重新授权");
            }
            if(input.category()!=null && !CATEGORIES.contains(input.category())) throw new BusinessException("案例分类无效");
            List<TrainingAttempt> started=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id)).toList();
            long submitted=started.stream().filter(TrainingAttempt::submitted).count();
            String topic=input.topic()==null?null:requireTopic(input.topic());
            if(input.difficulty()!=null) {
                if(input.difficulty()<1 || input.difficulty()>5) throw new BusinessException("难度星级为1到5");
                // Points are stars x rate and stars decide which reference ranges a student sees, so they freeze once anyone started.
                if(!started.isEmpty() && !input.difficulty().equals(c.getDifficulty())) throw new BusinessException("已有学生作答，不能再修改难度");
            }
            String key=null;
            if(input.answerKey()!=null) {
                if(!"DRAFT".equals(c.getStatus())) throw new BusinessException("已发布的案例不能修改答案键，请下线后新建版本");
                key=encode(validateKey(input.answerKey(),aiFindings(c).size(),false));
            }
            String title=input.title()==null?null:required(input.title(),128,"标题");
            String provenance=input.provenance()==null?null:required(input.provenance(),500,"来源与授权说明");
            String derivation=optional(input.derivationNote(),500,"派生说明");
            String note=input.disagreementNote()==null?null:limit(input.disagreementNote(),4000,"分歧说明");
            String normalizedScenario=input.scenarioId()==null?null:optional(input.scenarioId(),32,"场景编号");
            normalizedScenario=normalizedScenario==null||normalizedScenario.isBlank()?null:normalizedScenario;
            String normalizedDifficultyNote=input.difficultyNote()==null?null:limit(input.difficultyNote().strip(),500,"难度说明");
            String normalizedGroup=input.group()==null?null:(input.group().isBlank()?null:requireGroup(trackOf(c),input.group()));
            // Only real changes clear the privacy confirmation: the editor and the library seed re-send unchanged values.
            // Blank optional texts are stored as null, the same way TrainingCase.edit does.
            boolean textChanged=(title!=null && !title.equals(c.getTitle())) || (provenance!=null && !provenance.equals(c.getProvenance()))
                    || (derivation!=null && !Objects.equals(derivation.isBlank()?null:derivation,c.getDerivationNote()))
                    || (key!=null && !key.equals(c.getAnswerKeyJson()))
                    || (note!=null && !Objects.equals(note.isBlank()?null:note,c.getDisagreementNote()));
            // Consent is bound to every student-visible revision. Placement, difficulty and provenance changes
            // therefore invalidate a previous patient decision even when the teacher edits no narrative text.
            boolean studentVisibleChanged=(input.category()!=null && !Objects.equals(input.category(),c.getCategory()))
                    || (input.scenarioId()!=null && !Objects.equals(normalizedScenario,c.getScenarioId()))
                    || (input.sortOrder()!=null && !Objects.equals(input.sortOrder(),c.getSortOrder()))
                    || (topic!=null && !Objects.equals(topic,c.getTopic()))
                    || (input.difficulty()!=null && !Objects.equals(input.difficulty(),c.getDifficulty()))
                    || (input.difficultyNote()!=null && !Objects.equals(normalizedDifficultyNote,c.getDifficultyNote()))
                    || (input.group()!=null && !Objects.equals(normalizedGroup,c.getGroupCode()))
                    || (input.origin()!=null && !Objects.equals(input.origin(),c.getOrigin()));
            c.challenge(topic,input.difficulty(),normalizedDifficultyNote);
            if(input.group()!=null) c.placement(trackOf(c),normalizedGroup);
            if(input.origin()!=null) {
                if(!ORIGINS.contains(input.origin())) throw new BusinessException("题目来源无效");
                c.origin(input.origin());
            }
            c.edit(title,input.category(),normalizedScenario,provenance,derivation,input.sortOrder(),key,note);
            if(input.provenanceType()!=null) {
                if(!StagedContracts.PROVENANCE_TYPES.contains(input.provenanceType())) throw new BusinessException("数据来源类型无效");
                if(!input.provenanceType().equals(c.getProvenanceType())) { textChanged=true; studentVisibleChanged=true; }
                c.provenanceType(input.provenanceType());
            }
            // Invalidate previous acknowledgements before applying a new one in
            // this request. This lets a teacher edit and re-confirm in one save;
            // contentChanged() itself deliberately clears both acknowledgements.
            if(textChanged || studentVisibleChanged) {
                if(textChanged) c.contentChanged(); else c.configurationChanged();
                if(consentService!=null) consentService.supersedeForRevision(c.getId(), c.getContentRevision());
            }
            if(Boolean.TRUE.equals(input.privacyConfirmed())) {
                List<String> hits=privacyHits(c);
                if(!hits.isEmpty()) throw new BusinessException("以下内容可能含患者身份信息，请先修改："+String.join("、",hits));
                c.confirmPrivacy(d.getId());
                // The existing privacy acknowledgement explicitly covers all student-visible
                // images. Preserve that compatible path while exposing the dedicated media
                // review control for newly captured cases.
                // Legacy hand-created cases used this acknowledgement as their
                // combined image/privacy check. A real captured case has a
                // patient consent target and must use the dedicated media
                // checkbox before it can request consent or publish.
                if(!mediaReviewIssues(c).isEmpty() && !c.isCapturedVisit())
                    c.confirmMediaReview(d.getId());
            } else if(Boolean.FALSE.equals(input.privacyConfirmed()) || textChanged) c.confirmPrivacy(null);
            if(input.status()!=null && !input.status().equals(c.getStatus())) {
                switch(input.status()) {
                    case "PUBLISHED" -> {
                        if(!"DRAFT".equals(c.getStatus())) throw new BusinessException("已下线的案例不能重新发布，请新建版本");
                        validateKey(answerKey(c),aiFindings(c).size(),true);
                        requirePublishable(c);
                        requireCaseAssignments(c);
                        if(c.getTopic()==null || c.getDifficulty()==null) throw new BusinessException("发布前请选择专题和难度星级");
                        // Single-exam cases fall back to their profile's group; clinical and lab cases need an explicit one.
                        String group=c.getGroupCode()!=null?c.getGroupCode():defaultGroup(trackOf(c),c.getProfile());
                        if(group==null) throw new BusinessException("发布前请选择分组");
                        c.placement(trackOf(c),group);
                        c.publish(d.getId());
                    }
                    case "RETIRED" -> { if(!"PUBLISHED".equals(c.getStatus())) throw new BusinessException("只有已发布的案例可以下线"); c.state("RETIRED"); }
                    default -> throw new BusinessException("状态只能改为发布或下线");
                }
            }
            return teacherView(c,submitted);
        });
    }
    /** Acknowledge the manual review required for copied raster media. */
    public TeacherCase updateMediaReview(DoctorAccount d, Long id, MediaReviewInput input) {
        requireTeacher(d);
        if(input == null || input.confirmed() == null) throw new BusinessException("请明确影像媒体复核状态");
        return tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if(!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403,"只能操作自己创建的案例");
            if(!"DRAFT".equals(c.getStatus())) throw new BusinessException("只有草稿案例可以修改影像复核状态");
            List<String> issues = mediaReviewIssues(c);
            if(Boolean.TRUE.equals(input.confirmed()) && issues.isEmpty()) throw new BusinessException("当前案例没有待人工复核的影像");
            if(Boolean.TRUE.equals(input.confirmed())) {
                if(privacyHits(c).stream().anyMatch(hit -> !hit.endsWith("MEDIA_REVIEW_REQUIRED")))
                    throw new BusinessException("请先清除隐私扫描命中项");
                List<Media> current=decode(Objects.toString(c.getMediaJson(),"[]"),new TypeReference<List<Media>>(){});
                List<Media> released=builder.releaseMedia(current);
                if(!current.equals(released)) c.reviewedMedia(encode(released));
                if(!current.equals(released)) {
                    c.contentChanged();
                    if(consentService!=null) consentService.supersedeForRevision(c.getId(),c.getContentRevision());
                }
            }
            c.confirmMediaReview(Boolean.TRUE.equals(input.confirmed()) ? d.getId() : null);
            if(Boolean.FALSE.equals(input.confirmed())) c.confirmPrivacy(null);
            long submitted=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id) && a.submitted()).count();
            return teacherView(c,submitted);
        });
    }
    /** Authenticated owner preview, including quarantined copies, so the
     * teacher can actually inspect each page before acknowledging media. */
    public ExamMediaService.Preview teacherMediaPreview(DoctorAccount d, Long id, String ref) {
        requireTeacher(d);
        return tx.execute(s -> {
            TrainingCase c=lockCase(id);
            if(!Objects.equals(c.getCreatedBy(),d.getId())) throw new BusinessException(403,"只能复核自己创建案例的影像");
            Source source=sources(c).stream().filter(x -> Objects.equals(x.ref(),ref)).findFirst()
                    .orElseThrow(() -> new BusinessException(404,"教学影像页不存在"));
            String mediaId=ref.contains(":")?ref.substring(0,ref.indexOf(':')):ref;
            Media m=decode(Objects.toString(c.getMediaJson(),"[]"),new TypeReference<List<Media>>(){}).stream()
                    .filter(x -> x.id().equals(mediaId)).findFirst().orElseThrow(() -> new BusinessException(404,"教学影像不存在"));
            if(!m.key().startsWith("training/") && !m.key().startsWith("training-quarantine/"))
                throw new BusinessException(403,"影像来源不属于教学复核范围");
            return media.preview(m.bucket(),m.key(),m.mime(),source.page());
        });
    }
    /** Freezes one visit into a DRAFT staged case. Images are copied before the transaction; a failed save leaves orphan copies only. */
    public TeacherCase createStaged(DoctorAccount d,CreateStaged input) {
        requireTeacher(d);
        if(input==null || input.registrationId()==null) throw new BusinessException("请填写挂号记录编号");
        String code=Objects.toString(input.caseCode(),"").strip().toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z0-9-]{1,32}")) throw new BusinessException("案例编号只能用大写字母、数字和连字符，最多32位");
        String title=required(input.title(),128,"标题");
        String category=Objects.toString(input.category(),"");
        if(!CATEGORIES.contains(category)) throw new BusinessException("案例分类无效");
        String type=Objects.toString(input.provenanceType(),"");
        if(!StagedContracts.PROVENANCE_TYPES.contains(type)) throw new BusinessException("请选择数据来源类型");
        String provenance=required(input.provenance(),500,"来源与授权说明");
        String derivation=optional(input.derivationNote(),500,"派生说明");
        String topic=topicOrNull(input.topic());
        String group=input.group()==null || input.group().isBlank()?null:requireGroup("CLINICAL",input.group());
        if(tx.execute(s -> cases.existsByCaseCode(code))) throw new BusinessException("案例编号已存在");
        StagedCaseBuilder.Built b=builder.build(input.registrationId());
        return createStagedFromBuilt(d,input,b);
    }

    /** Used by the asynchronous real-visit capture job after it has completed its single source freeze. */
    TeacherCase createStagedFromBuilt(DoctorAccount d,CreateStaged input,StagedCaseBuilder.Built b) {
        requireTeacher(d);
        if (input==null || input.registrationId()==null) throw new BusinessException("请填写挂号记录编号");
        String code=Objects.toString(input.caseCode(),"").strip().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9-]{1,32}")) throw new BusinessException("案例编号只能用大写字母、数字和连字符，最多32位");
        String title=required(input.title(),128,"标题");
        String category=Objects.toString(input.category(),"");
        if (!CATEGORIES.contains(category)) throw new BusinessException("案例分类无效");
        String type=Objects.toString(input.provenanceType(),"");
        if (!StagedContracts.PROVENANCE_TYPES.contains(type)) throw new BusinessException("请选择数据来源类型");
        String provenance=required(input.provenance(),500,"来源与授权说明");
        String derivation=optional(input.derivationNote(),500,"派生说明");
        String topic=topicOrNull(input.topic());
        String group=input.group()==null || input.group().isBlank()?null:requireGroup("CLINICAL",input.group());
        List<Source> allSources=b.result().exams().stream().flatMap(e -> e.sources().stream()).toList();
        List<String> quality=b.result().exams().stream().flatMap(e -> e.qualityIssues().stream()).toList();
        List<String> missing=b.result().exams().stream().flatMap(e -> e.missingInformation().stream()).toList();
        return tx.execute(s -> {
            if(cases.existsByCaseCode(code)) throw new BusinessException("案例编号已存在");
            TrainingCase c=new TrainingCase(code,title,b.profile(),category,null,null,null,1,encode(allSources),encode(b.aiFindings()),
                    encode(new Quality(quality,missing)),encode(b.teacherFindings()),provenance,derivation,input.sortOrder()==null?0:input.sortOrder(),d.getId());
            c.staged(type,encode(b.media()),encode(b.privacy()));
            c.consentTarget(b.patientId(),b.registrationId(),null,null);
            c.challenge(topic,null,null);
            c.placement("CLINICAL",group);
            c.answerKey(encode(b.findingKey()));
            c=cases.saveAndFlush(c);
            stages.save(new TrainingCaseStage(c.getId(),StagedContracts.CONSULT,"CONSULT",encode(b.consult()),encode(b.consultKey())));
            stages.save(new TrainingCaseStage(c.getId(),StagedContracts.ORDER,"ORDER",encode(b.order()),encode(b.orderKey())));
            stages.save(new TrainingCaseStage(c.getId(),StagedContracts.RESULT,"RESULT",encode(b.result()),encode(b.resultKey())));
            stages.flush();
            return teacherView(c,0);
        });
    }
    /** Freezes the lab results of one visit into a DRAFT lab-reading case with a single LAB stage. */
    public TeacherCase createLabReading(DoctorAccount d,CreateLabReading input) {
        requireTeacher(d);
        if(input==null || input.registrationId()==null) throw new BusinessException("请填写挂号记录编号");
        String code=Objects.toString(input.caseCode(),"").strip().toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z0-9-]{1,32}")) throw new BusinessException("案例编号只能用大写字母、数字和连字符，最多32位");
        String title=required(input.title(),128,"标题");
        String category=input.category()==null || input.category().isBlank()?"ABNORMAL":input.category();
        if(!CATEGORIES.contains(category)) throw new BusinessException("案例分类无效");
        String type=Objects.toString(input.provenanceType(),"");
        if(!StagedContracts.PROVENANCE_TYPES.contains(type)) throw new BusinessException("请选择数据来源类型");
        String provenance=required(input.provenance(),500,"来源与授权说明");
        String derivation=optional(input.derivationNote(),500,"派生说明");
        String topic=topicOrNull(input.topic());
        String group=input.group()==null || input.group().isBlank()?null:requireGroup("LAB",input.group());
        if(tx.execute(s -> cases.existsByCaseCode(code))) throw new BusinessException("案例编号已存在");
        StagedCaseBuilder.LabBuilt b=builder.buildLabReading(input.registrationId());
        return tx.execute(s -> {
            if(cases.existsByCaseCode(code)) throw new BusinessException("案例编号已存在");
            TrainingCase c=new TrainingCase(code,title,"LAB",category,null,null,null,1,"[]","[]",encode(new Quality(List.of(),List.of())),"[]",
                    provenance,derivation,input.sortOrder()==null?0:input.sortOrder(),d.getId());
            c.labReading(type,encode(b.privacy()));
            c.consentTarget(b.patientId(),b.registrationId(),null,null);
            c.challenge(topic,null,null);
            c.placement("LAB",group);
            c=cases.saveAndFlush(c);
            stages.save(new TrainingCaseStage(c.getId(),LAB_STAGE,StagedContracts.LAB,encode(b.content()),encode(b.key())));
            stages.flush();
            return teacherView(c,0);
        });
    }
    /**
     * Draft-only edits of one stage. Consultation text may be rewritten (e.g. to scrub identifiers); order and result
     * content are frozen from the visit. Stage 3 finding keys are edited through {@link #updateCase}, lab keys here.
     * Every edit clears the privacy confirmation because keys are shown to students too.
     */
    public TeacherCase updateStage(DoctorAccount d,Long id,int stageNo,StageEdit input) {
        requireTeacher(d);
        if(input==null || (input.content()==null && input.key()==null)) throw new BusinessException("请求内容为空");
        return tx.execute(s -> {
            TrainingCase c=lockCase(id);
            if(!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403,"只能操作自己创建的案例");
            if(!c.hasStages()) throw new BusinessException("该案例不是分阶段案例");
            if(!"DRAFT".equals(c.getStatus())) throw new BusinessException("已发布的案例不能修改，请下线后新建版本");
            TrainingCaseStage stage=stages.findByCaseIdAndStageNo(id,stageNo).orElseThrow(() -> new BusinessException(404,"阶段不存在"));
            String content=null, key=null;
            if(input.content()!=null && StagedContracts.LAB.equals(stage.getStageType())) {
                // Only the scene text and the teacher-written earlier results may change; this visit's values and ranges stay frozen.
                ReadingContent old=decode(stage.getContentJson(),new TypeReference<ReadingContent>(){});
                ReadingContent x=convert(input.content(),ReadingContent.class);
                content=encode(new ReadingContent(old.age(),old.gender(),opt(x.context(),500,"场景说明"),old.labs(),LabScripts.validatePriors(x.priors())));
            } else if(input.content()!=null) {
                if(!"CONSULT".equals(stage.getStageType())) throw new BusinessException("开单和结果阶段的内容来自原始记录，不能修改");
                ConsultContent old=decode(stage.getContentJson(),new TypeReference<ConsultContent>(){});
                ConsultContent x=convert(input.content(),ConsultContent.class);
                content=encode(new ConsultContent(x.age(),opt(x.gender(),16,"性别"),opt(x.allergyHistory(),1000,"过敏史"),opt(x.chiefComplaint(),1000,"主诉"),
                        opt(x.presentIllness(),4000,"现病史"),opt(x.pastHistory(),2000,"既往史"),opt(x.physicalExam(),2000,"体格检查"),
                        validateQuestions(x.questions()), opt(x.triageSummary(),1200,"AI 分诊摘要"), opt(x.teachingSummary(),4000,"脱敏问诊摘要")));
            }
            if(input.key()!=null) key=encode((Object)switch(stage.getStageType()) {
                case "CONSULT" -> {
                    ConsultKey x=convert(input.key(),ConsultKey.class);
                    yield new ConsultKey(opt(x.impression(),1000,"初步判断"),opt(x.note(),1000,"说明"),
                            x.keyQuestions()==null?null:x.keyQuestions().stream().filter(Objects::nonNull).map(String::strip).distinct().toList());
                }
                case "ORDER" -> validateOrderKey(convert(input.key(),OrderKey.class),decode(stage.getContentJson(),new TypeReference<OrderContent>(){}));
                case "RESULT" -> {
                    ResultKey old=decode(stage.getKeyJson(),new TypeReference<ResultKey>(){});
                    ResultKey x=convert(input.key(),ResultKey.class);
                    yield new ResultKey(validateLabKey(x.labs(),labTotal(decode(stage.getContentJson(),new TypeReference<ResultContent>(){})),false),old.teacherFindings(),
                            input.key().has("summary")?opt(x.summary(),3000,"教师结果解读"):old.summary(),
                            input.key().has("rationale")?opt(x.rationale(),3000,"教师诊断依据与步骤"):old.rationale());
                }
                case StagedContracts.LAB -> {
                    ReadingKey x=convert(input.key(),ReadingKey.class);
                    int metrics=labTotal(decode(stage.getContentJson(),new TypeReference<ReadingContent>(){}).labs());
                    yield new ReadingKey(validateLabKey(x.labs(),metrics,false),opt(x.note(),1000,"说明"),LabScripts.validate(x.script(),metrics));
                }
                default -> throw new IllegalStateException(stage.getStageType());
            });
            stage.edit(content,key);
            stages.save(stage);
            c.confirmPrivacy(null);
            c.contentChanged();
            if(consentService!=null) consentService.supersedeForRevision(c.getId(), c.getContentRevision());
            long submitted=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id) && a.submitted()).count();
            return teacherView(c,submitted);
        });
    }

    /** Applies the AI teaching rewrite produced during a real-visit capture. */
    TeacherCase applyCaptureDeidentified(DoctorAccount d, Long id, com.cloudbrain.common.training.TrainingDeidentifyContracts.Result draft) {
        requireTeacher(d);
        if (draft == null || !draft.modelUsed()) throw new BusinessException("AI 脱敏草案无效");
        return tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403,"只能操作自己创建的案例");
            if (!"DRAFT".equals(c.getStatus()) || !c.isStaged()) throw new BusinessException("只有分阶段草稿可以应用脱敏结果");
            TrainingCaseStage stage = stages.findByCaseIdAndStageNo(id, StagedContracts.CONSULT).orElseThrow(() -> new BusinessException("问诊阶段不存在"));
            ConsultContent old = decode(stage.getContentJson(), new TypeReference<ConsultContent>(){});
            ConsultContent next = new ConsultContent(old.age(), old.gender(), old.allergyHistory(), old.chiefComplaint(),
                    old.presentIllness(), old.pastHistory(), old.physicalExam(), old.questions(),
                    draft.triageSummary(), draft.consultation());
            stage.edit(encode(next), stage.getKeyJson()); stages.save(stage);
            c.edit(required(draft.sanitizedTitle(),128,"脱敏标题"),null,null,null,
                    null,null,null,null);
            c.confirmPrivacy(null); c.contentChanged();
            if (consentService != null) consentService.supersedeForRevision(c.getId(), c.getContentRevision());
            long submitted=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id) && a.submitted()).count();
            return teacherView(c,submitted);
        });
    }
    /**
     * Builds an AI teaching proposal from a privacy-scanned, server-owned snapshot. The snapshot deliberately omits
     * patient/visit/order identifiers, source references and media locations; the model can only propose content.
     */
    /** Expands a thin lab snapshot into the standard panel and fills expected flags from the record. */
    public TeacherCase fillLabPanel(DoctorAccount d, Long id) {
        requireTeacher(d);
        return tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能操作自己创建的案例");
            if (!"DRAFT".equals(c.getStatus())) throw new BusinessException("只有草稿可以生成检验指标");
            if (!c.isStaged()) throw new BusinessException("只有分阶段病例可以生成检验指标");
            TrainingCaseStage stage = stages.findByCaseIdAndStageNo(id, StagedContracts.RESULT)
                    .orElseThrow(() -> new BusinessException(404, "结果阶段不存在"));
            ResultContent old = decode(stage.getContentJson(), new TypeReference<ResultContent>() {});
            String record = recordText(id);
            List<LabKey> keys = new ArrayList<>();
            List<LabBlock> labs = LabPanels.expand(old.labs(), record, keys);
            ResultKey previous = decode(stage.getKeyJson(), new TypeReference<ResultKey>() {});
            stage.edit(encode(new ResultContent(old.exams(), labs)), encode(new ResultKey(keys, previous.teacherFindings(), previous.summary(), previous.rationale())));
            stages.save(stage);
            c.confirmPrivacy(null);
            c.contentChanged();
            if (consentService != null) consentService.supersedeForRevision(c.getId(), c.getContentRevision());
            long submitted = attempts.findByCaseId(id).stream().filter(TrainingAttempt::submitted).count();
            return teacherView(c, submitted);
        });
    }

    private String recordText(Long caseId) {
        StringBuilder text = new StringBuilder();
        stages.findByCaseIdAndStageNo(caseId, StagedContracts.CONSULT).ifPresent(stage -> {
            ConsultContent consult = decode(stage.getContentJson(), new TypeReference<ConsultContent>() {});
            text.append(Objects.toString(consult.chiefComplaint(), "")).append(Objects.toString(consult.presentIllness(), ""));
            ConsultKey key = decode(stage.getKeyJson(), new TypeReference<ConsultKey>() {});
            text.append(Objects.toString(key.impression(), ""));
        });
        return text.toString();
    }

    public TrainingDraftContracts.Result generateAiDraft(DoctorAccount d, Long id) {
        requireTeacher(d);
        TrainingDraftContracts.Request request = tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能操作自己创建的案例");
            if (!"DRAFT".equals(c.getStatus())) throw new BusinessException("只有草稿可以生成 AI 实训草案");
            if (!c.hasStages() || !c.isStaged()) throw new BusinessException("只有分阶段病例支持 AI 实训草案");
            List<String> hits = privacyHits(c);
            if (c.getPrivacyJson() == null || c.getPrivacyJson().isBlank()) throw new BusinessException("当前案例尚未完成隐私扫描，不能调用 AI");
            if (!hits.isEmpty()) throw new BusinessException("隐私扫描发现未脱敏内容，请先修改：" + String.join("、", hits));
            return new TrainingDraftContracts.Request(c.getCaseType(), c.getProfile(), c.getTitle(), draftSnapshot(c));
        });
        TrainingDraftContracts.Result result = ai.generateTrainingDraft(request);
        validateAiDraft(result);
        return result;
    }

    /** Applies a validated proposal to stage 1. This always clears privacy confirmation and advances the revision. */
    public TeacherCase applyAiDraft(DoctorAccount d, Long id, TrainingDraftContracts.ApplyRequest input) {
        requireTeacher(d);
        if (input == null || input.draft() == null) throw new BusinessException("缺少 AI 实训草案");
        TrainingDraftContracts.Result draft = input.draft();
        validateAiDraft(draft);
        return tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能操作自己创建的案例");
            if (!"DRAFT".equals(c.getStatus())) throw new BusinessException("已发布的案例不能采纳 AI 草案");
            if (!c.isStaged()) throw new BusinessException("只有分阶段病例支持 AI 实训草案");
            TrainingCaseStage stage = stages.findByCaseIdAndStageNo(id, StagedContracts.CONSULT)
                    .orElseThrow(() -> new BusinessException(404, "问诊阶段不存在"));
            ConsultContent old = decode(stage.getContentJson(), new TypeReference<ConsultContent>() {});
            List<ConsultQuestion> questions = draft.questions().stream()
                    .map(q -> new ConsultQuestion(q.id(), q.category(), q.prompt(), q.answer(), q.after()))
                    .toList();
            ConsultContent content = new ConsultContent(old.age(), old.gender(), old.allergyHistory(), old.chiefComplaint(),
                    old.presentIllness(), old.pastHistory(), old.physicalExam(), questions, old.triageSummary(), old.teachingSummary());
            ConsultKey key = new ConsultKey(draft.impression(), draft.note(), draft.questions().stream().filter(TrainingDraftContracts.Question::key)
                    .map(TrainingDraftContracts.Question::id).toList());
            stage.edit(encode(content), encode(key));
            stages.save(stage);
            c.confirmPrivacy(null);
            c.contentChanged();
            if (consentService != null) consentService.supersedeForRevision(c.getId(), c.getContentRevision());
            long submitted = attempts.findAll().stream().filter(a -> a.getCaseId().equals(id) && a.submitted()).count();
            return teacherView(c, submitted);
        });
    }

    static void validateAiDraft(TrainingDraftContracts.Result draft) {
        if (draft == null || !draft.modelUsed()) throw new BusinessException("AI 实训草案无效，请改为手工编辑");
        requiredDraftText(draft.suggestedTitle(), 128);
        requiredDraftText(draft.impression(), 1000);
        optionalDraftText(draft.scenario(), 500);
        optionalDraftText(draft.note(), 1000);
        if (draft.questions() == null || draft.questions().size() < 3 || draft.questions().size() > 20)
            throw new BusinessException("AI 实训草案的问题数量无效");
        Set<String> ids = new LinkedHashSet<>();
        for (TrainingDraftContracts.Question q : draft.questions()) {
            if (q == null || q.id() == null || !q.id().matches("q[0-9A-Za-z_-]{0,31}") || !ids.add(q.id()))
                throw new BusinessException("AI 实训草案的问题编号无效");
            if (!StagedContracts.QUESTION_CATEGORIES.contains(q.category())) throw new BusinessException("AI 实训草案的问题分类无效");
            requiredDraftText(q.prompt(), 100);
            requiredDraftText(q.answer(), 1000);
            if (q.after() != null) for (String previous : q.after()) if (!ids.contains(previous) || q.id().equals(previous))
                throw new BusinessException("AI 实训草案引用了尚未出现的问题");
        }
        if (draft.difficulty() < 1 || draft.difficulty() > 5) throw new BusinessException("AI 实训草案难度无效");
        validateDraftList(draft.difficultyReasons(), 5, 100);
        validateDraftList(draft.reviewChecklist(), 8, 160);
        if (draft.orders() != null) {
            if (draft.orders().size() > 80) throw new BusinessException("AI 开单判断过多");
            Set<String> codes = new HashSet<>();
            for (TrainingDraftContracts.OrderItem item : draft.orders()) {
                if (item == null || item.code() == null || item.code().isBlank() || !codes.add(item.code()))
                    throw new BusinessException("AI 开单判断编码无效");
                if (!StagedContracts.LEVELS.contains(Objects.toString(item.level(), "")))
                    throw new BusinessException("AI 开单判断级别无效");
                optionalDraftText(item.reason(), 200);
            }
        }
        optionalDraftText(draft.orderNote(), 500);
        if (draft.labs() != null) {
            if (draft.labs().size() > 80) throw new BusinessException("AI 检验判断过多");
            Set<Integer> indexes = new HashSet<>();
            for (TrainingDraftContracts.LabItem item : draft.labs()) {
                if (item == null || item.index() < 0 || !indexes.add(item.index())) throw new BusinessException("AI 检验判断序号无效");
                if (!StagedContracts.LAB_FLAGS.contains(Objects.toString(item.expected(), ""))) throw new BusinessException("AI 检验判断只能是正常、偏高或偏低");
                optionalDraftText(item.note(), 200);
            }
        }
    }

    private static void requiredDraftText(String value, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max) throw new BusinessException("AI 实训草案文本无效");
    }
    private static void optionalDraftText(String value, int max) {
        if (value != null && value.strip().length() > max) throw new BusinessException("AI 实训草案文本过长");
    }
    private static void validateDraftList(List<String> values, int maxItems, int maxLength) {
        if (values == null || values.size() > maxItems) throw new BusinessException("AI 实训草案列表无效");
        for (String value : values) if (value == null || value.isBlank() || value.strip().length() > maxLength)
            throw new BusinessException("AI 实训草案列表内容无效");
    }

    private String draftSnapshot(TrainingCase c) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("caseType", c.getCaseType());
        snapshot.put("profile", c.getProfile());
        snapshot.put("title", c.getTitle());
        snapshot.put("quality", tree(c.getAiQualityJson()));
        List<Map<String, Object>> stageRows = new ArrayList<>();
        for (TrainingCaseStage stage : stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("stageNo", stage.getStageNo());
            row.put("stageType", stage.getStageType());
            if ("CONSULT".equals(stage.getStageType())) {
                ConsultContent x = decode(stage.getContentJson(), new TypeReference<ConsultContent>() {});
                row.put("content", obj("age", x.age(), "gender", Objects.toString(x.gender(), ""),
                        "allergyHistory", Objects.toString(x.allergyHistory(), ""), "chiefComplaint", Objects.toString(x.chiefComplaint(), ""),
                        "presentIllness", Objects.toString(x.presentIllness(), ""), "pastHistory", Objects.toString(x.pastHistory(), ""),
                        "physicalExam", Objects.toString(x.physicalExam(), ""), "questions", safeQuestions(x.questions())));
                ConsultKey k = decode(stage.getKeyJson(), new TypeReference<ConsultKey>() {});
                row.put("teachingKey", obj("impression", Objects.toString(k.impression(), ""), "note", Objects.toString(k.note(), ""),
                        "keyQuestions", Objects.requireNonNullElse(k.keyQuestions(), List.of())));
            } else if ("ORDER".equals(stage.getStageType())) {
                OrderContent x = decode(stage.getContentJson(), new TypeReference<OrderContent>() {});
                List<OrderOption> options = x.options() == null ? List.of() : x.options();
                row.put("content", obj("options", options.stream().map(o -> obj(
                        "code", Objects.toString(o.code(), ""), "kind", Objects.toString(o.kind(), ""),
                        "name", Objects.toString(o.name(), ""), "category", Objects.toString(o.category(), ""))).toList()));
            } else if ("RESULT".equals(stage.getStageType())) {
                ResultContent x = decode(stage.getContentJson(), new TypeReference<ResultContent>() {});
                row.put("content", resultSnapshot(x));
            } else {
                row.put("content", safeReading(stage.getContentJson()));
            }
            stageRows.add(row);
        }
        snapshot.put("stages", stageRows);
        try { return json.writeValueAsString(snapshot); }
        catch (Exception e) { throw new BusinessException("无法构造脱敏病例快照"); }
    }
    private List<Map<String, Object>> safeQuestions(List<ConsultQuestion> values) {
        return Objects.requireNonNullElse(values, List.<ConsultQuestion>of()).stream().map(q -> Map.of(
                "id", Objects.toString(q.id(), ""), "category", Objects.toString(q.category(), ""),
                "prompt", Objects.toString(q.prompt(), ""), "answer", Objects.toString(q.answer(), ""),
                "after", Objects.requireNonNullElse(q.after(), List.of()))).toList();
    }
    private Map<String, Object> resultSnapshot(ResultContent x) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<ExamBlock> exams = x.exams() == null ? List.of() : x.exams();
        List<LabBlock> labs = x.labs() == null ? List.of() : x.labs();
        out.put("exams", exams.stream().map(e -> obj(
                "itemName", Objects.toString(e.itemName(), ""), "profile", Objects.toString(e.profile(), ""),
                "findings", (e.findings() == null ? List.<Finding>of() : e.findings()).stream().map(f -> obj(
                        "structure", Objects.toString(f.structure(), ""), "status", Objects.toString(f.status(), ""),
                        "description", Objects.toString(f.description(), ""), "measurement", Objects.toString(f.measurement(), ""),
                        "origin", Objects.toString(f.origin(), ""), "limitation", Objects.toString(f.limitation(), ""))).toList(),
                "qualityIssues", Objects.requireNonNullElse(e.qualityIssues(), List.of()), "missingInformation", Objects.requireNonNullElse(e.missingInformation(), List.of()))).toList());
        out.put("labs", labs.stream().map(l -> obj(
                "itemName", Objects.toString(l.itemName(), ""), "metrics", (l.metrics() == null ? List.<LabMetric>of() : l.metrics()).stream().map(m -> obj(
                        "index", m.index(), "name", Objects.toString(m.name(), ""), "value", Objects.toString(m.value(), ""),
                        "unit", Objects.toString(m.unit(), ""), "reference", Objects.toString(m.reference(), ""))).toList())).toList());
        return out;
    }
    private static Map<String, Object> obj(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) result.put(String.valueOf(values[i]), values[i + 1]);
        return result;
    }
    private JsonNode safeReading(String content) {
        JsonNode node = tree(content);
        if (node == null || !node.isObject()) return json.createObjectNode();
        ((com.fasterxml.jackson.databind.node.ObjectNode) node).remove(List.of("sourceRefs", "sources", "media", "attachmentId", "patientId", "registrationId", "orderId", "taskId"));
        return node;
    }
    /**
     * Asks ai-service for a star suggestion from server-built case features. Only difficulty_ai* is written;
     * the teacher still confirms the stars through {@link #updateCase}. The model call runs outside the transaction.
     */
    public TeacherCase aiDifficulty(DoctorAccount d,Long id) {
        requireTeacher(d);
        DifficultyContracts.Request request=tx.execute(s -> {
            TrainingCase c=cases.findById(id).orElseThrow(() -> new BusinessException(404,"案例不存在"));
            return new DifficultyContracts.Request(c.getCaseType(),c.getTitle(),difficultyFeatures(c));
        });
        DifficultyContracts.Result r;
        try { r=ai.rateTrainingDifficulty(request); }
        catch(RuntimeException e) {
            String m=Objects.toString(e.getMessage(),"");
            throw new BusinessException(m.contains("请手动选择星级")?m:AI_UNAVAILABLE);
        }
        List<String> reasons=r==null?null:validAiReasons(r);
        if(reasons==null) throw new BusinessException("AI 评估结果无效，请手动选择星级");
        return tx.execute(s -> {
            TrainingCase c=cases.findById(id).orElseThrow(() -> new BusinessException(404,"案例不存在"));
            boolean started=!attempts.findAll().stream().filter(a -> a.getCaseId().equals(id)).toList().isEmpty();
            String topic=acceptedTopic(r.topic());
            String group=acceptedGroup(trackOf(c),r.group());
            String note=r.note();
            if(note==null && !reasons.isEmpty()) note=String.join("；",reasons);
            if(note!=null && note.length()>500) note=note.substring(0,500);
            c.challenge(topic, started ? null : r.stars(), note);
            if(group!=null) c.placement(trackOf(c),group);
            c.configurationChanged();
            c.aiDifficulty(r.stars(),encode(reasons));
            long submitted=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id) && a.submitted()).count();
            return teacherView(c,submitted);
        });
    }
    private static String acceptedTopic(String topic) {
        return topic!=null && TOPICS.containsKey(topic) ? topic : null;
    }
    private static String acceptedGroup(String track,String group) {
        return group!=null && GROUPS.get(track).containsKey(group) ? group : null;
    }
    /** Null when the model output is out of range; ai-service validates too, this guards the stored copy. */
    static List<String> validAiReasons(DifficultyContracts.Result r) {
        if(r.stars()<1 || r.stars()>5 || r.reasons()==null || r.reasons().size()>5) return null;
        for(String x:r.reasons()) if(x==null || x.length()>100) return null;
        return List.copyOf(r.reasons());
    }
    /**
     * Published cases by track and group (stars ascending) plus the ranking. Only submitted attempts of enabled students on
     * published, rated cases count; a retired case drops out of the board. track (and group within it) narrows the ranking
     * and "me" only. A case's topic is included only once the student submitted it.
     */
    public Leaderboard leaderboard(DoctorAccount d,String track,String group) {
        requireStudent(d);
        String scopeTrack=track==null || track.isBlank()?null:requireTrack(track);
        String scopeGroup=group==null || group.isBlank()?null:scopeTrack==null?fail("请先选择专栏"):requireGroup(scopeTrack,group);
        return tx.execute(s -> {
            if (consentService != null) consentService.expirePending();
            Set<Long> allowedCaseIds=allowedCaseIds(d);
            List<TrainingCase> published=cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED").stream()
                    .filter(c -> allowedCaseIds == null || allowedCaseIds.contains(c.getId()))
                    .filter(c -> consentService == null || consentService.studentVisible(c)).toList();
            Map<Long,TrainingCase> byId=published.stream().collect(Collectors.toMap(TrainingCase::getId,c -> c));
            // The repository view may be immutable (for example a cached Map.of in tests); the
            // session filter below intentionally removes students outside the current invite.
            Map<Long,TrainingStudents.Student> people=new HashMap<>(students.all());
            if (assignmentStore != null && d.getTrainingInviteId() != null) {
                people.entrySet().removeIf(e -> !Objects.equals(e.getValue().inviteId(), d.getTrainingInviteId()));
            } else if (assignmentStore != null) {
                people.clear();
            }
            List<TrainingAttempt> all=attempts.findAll().stream().filter(a -> byId.containsKey(a.getCaseId())).toList();
            Map<Long,TrainingAttempt> mine=all.stream().filter(a -> a.getStudentId().equals(d.getId()))
                    .collect(Collectors.toMap(TrainingAttempt::getCaseId,a -> a,(x,y) -> x));
            record Scored(TrainingAttempt a,TrainingCase c,double rate) {}
            List<Scored> scored=all.stream().filter(TrainingAttempt::submitted)
                    .filter(a -> { TrainingStudents.Student p=people.get(a.getStudentId()); return p!=null && p.enabled(); })
                    .map(a -> new Scored(a,byId.get(a.getCaseId()),rateFor(byId.get(a.getCaseId()),a))).toList();
            Map<Long,List<Double>> caseRates=scored.stream().collect(Collectors.groupingBy(x -> x.c().getId(),Collectors.mapping(Scored::rate,Collectors.toList())));

            List<LeaderTrack> tracks=new ArrayList<>();
            for(Map.Entry<String,String> t:TRACKS.entrySet()) {
                List<LeaderGroup> groups=new ArrayList<>();
                for(Map.Entry<String,String> g:GROUPS.get(t.getKey()).entrySet()) {
                    List<LeaderCase> list=published.stream().filter(c -> t.getKey().equals(trackOf(c)) && g.getKey().equals(groupOf(c)))
                            .sorted(Comparator.comparing((TrainingCase c) -> c.getDifficulty()==null?99:c.getDifficulty())
                                    .thenComparingInt(TrainingCase::getSortOrder).thenComparing(TrainingCase::getId))
                            .map(c -> {
                                List<Double> rates=caseRates.getOrDefault(c.getId(),List.of());
                                TrainingAttempt a=mine.get(c.getId());
                                boolean done=a!=null && a.submitted();
                                Double my=done?rateFor(c,a):null;
                                return new LeaderCase(c.getId(),c.getCaseCode(),c.getTitle(),c.getCaseType(),c.getDifficulty(),rates.size(),
                                        rates.size()>=MIN_FOR_AVERAGE?round4(rates.stream().mapToDouble(Double::doubleValue).average().orElse(0)):null,
                                        a==null?"NOT_STARTED":a.getStatus(),my,my==null||c.getDifficulty()==null?null:points(my,c.getDifficulty()),
                                        c.getDifficulty()==null?0:c.getDifficulty()*POINTS_PER_STAR,c.getOrigin(),c.getPublishedAt(),fresh(c),
                                        done?c.getTopic():null,c.getProvenanceType());
                            }).toList();
                    if(!list.isEmpty()) groups.add(new LeaderGroup(g.getKey(),g.getValue(),list));
                }
                tracks.add(new LeaderTrack(t.getKey(),t.getValue(),groups));
            }

            record Total(Long studentId,int points,int solved,double avgRate,LocalDateTime last) {}
            Map<Long,List<Scored>> byStudent=scored.stream().filter(x -> x.c().getDifficulty()!=null)
                    .filter(x -> scopeTrack==null || scopeTrack.equals(trackOf(x.c())))
                    .filter(x -> scopeGroup==null || scopeGroup.equals(groupOf(x.c())))
                    .collect(Collectors.groupingBy(x -> x.a().getStudentId()));
            List<Total> totals=byStudent.entrySet().stream().map(e -> new Total(e.getKey(),
                    e.getValue().stream().mapToInt(x -> points(x.rate(),x.c().getDifficulty())).sum(),e.getValue().size(),
                    round4(e.getValue().stream().mapToDouble(Scored::rate).average().orElse(0)),
                    e.getValue().stream().map(x -> x.a().getSubmittedAt()).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(LocalDateTime.MIN)))
                    .sorted(Comparator.comparingInt(Total::points).reversed().thenComparing(Comparator.comparingDouble(Total::avgRate).reversed())
                            .thenComparing(Total::last).thenComparing(Total::studentId)).toList();
            List<RankRow> ranking=new ArrayList<>();
            Standing me=new Standing(null,0,0,null);
            for(int i=0;i<totals.size();i++) {
                Total t=totals.get(i);
                boolean isMe=t.studentId().equals(d.getId());
                ranking.add(new RankRow(i+1,people.get(t.studentId()).displayName(),t.points(),t.solved(),t.avgRate(),isMe));
                if(isMe) me=new Standing(i+1,t.points(),t.solved(),t.avgRate());
            }
            return new Leaderboard(scopeTrack,scopeGroup,me,tracks,ranking);
        });
    }
    public StudentProfile profile(DoctorAccount d) {
        requireStudent(d);
        return new StudentProfile(d.getUsername(),d.getName());
    }
    /** 2-16 letters, digits, Chinese, _ or -; unique among students' display IDs and login usernames. */
    public StudentProfile updateProfile(DoctorAccount d,ProfileEdit input) {
        requireStudent(d);
        String v=Objects.toString(input==null?null:input.displayName(),"").strip();
        if(!DISPLAY_NAME.matcher(v).matches()) throw new BusinessException("学生ID为 2 到 16 位中文、字母、数字、下划线或连字符");
        synchronized(DISPLAY_NAME) {
            if(students.displayNameTaken(v,d.getId())) throw new BusinessException("该学生ID已被使用，请换一个");
            students.updateDisplayName(d.getId(),v);
        }
        return new StudentProfile(d.getUsername(),v);
    }
    private static final java.util.regex.Pattern DISPLAY_NAME=java.util.regex.Pattern.compile("[\\p{IsHan}A-Za-z0-9_-]{2,16}");
    public List<InviteView> invites(DoctorAccount d) {
        requireTeacher(d);
        return allInvites();
    }
    public List<InviteView> allInvites() {
        return tx.execute(s -> invites.findAllByOrderByIdDesc().stream().map(i -> inviteView(i, i.getShareCode())).toList());
    }
    public InviteView createInvite(DoctorAccount d,CreateInvite input) {
        requireTeacher(d);
        return createInvite(d.getId(),TrainingInvite.DOCTOR,input);
    }
    /** The plaintext code is returned to the teacher and kept so the registration link can be opened again. */
    public InviteView createInvite(Long createdBy,String creatorType,CreateInvite input) {
        if(input==null) throw new BusinessException("请求内容为空");
        String label=required(input.label(),64,"场次名称");
        int max=input.maxUses()==null?0:input.maxUses();
        if(max<1 || max>500) throw new BusinessException("名额为1–500");
        LocalDateTime expires=expiry(input.expiresAt());
        return tx.execute(s -> {
            String code; String hash;
            do { code=newCode(); hash=inviteHash(code); } while(invites.existsByCodeHash(hash));
            TrainingInvite created=new TrainingInvite(hash,label,max,expires,createdBy,creatorType);
            created.rememberCode(hash, code);
            created=invites.saveAndFlush(created);
            if (assignmentStore != null) assignmentStore.assignPublishedLibraryCases(created.getId(), createdBy);
            return inviteView(created,code);
        });
    }
    public InviteView updateInvite(DoctorAccount d,Long id,UpdateInvite input) {
        requireTeacher(d);
        return updateInvite(id,input);
    }
    public InviteView updateInvite(Long id,UpdateInvite input) {
        if(input==null) throw new BusinessException("请求内容为空");
        return tx.execute(s -> {
            TrainingInvite i=invites.findById(id).orElseThrow(() -> new BusinessException(404,"邀请码不存在"));
            if(input.maxUses()!=null && (input.maxUses()<i.getUsedCount() || input.maxUses()>500)) throw new BusinessException("名额不能少于已用数，且不超过500");
            i.edit(input.label()==null?null:required(input.label(),64,"场次名称"),input.maxUses(),
                    input.expiresAt()==null?null:expiry(input.expiresAt()),input.enabled());
            return inviteView(i, i.getShareCode());
        });
    }
    /** Issues a new code when the original was not stored. The previous code stops working. */
    public InviteView rotateInviteCode(DoctorAccount d, Long id) {
        requireTeacher(d);
        return tx.execute(s -> {
            TrainingInvite invite = invites.findById(id).orElseThrow(() -> new BusinessException(404, "邀请码不存在"));
            String code;
            String hash;
            do { code = newCode(); hash = inviteHash(code); } while (invites.existsByCodeHash(hash));
            invite.rememberCode(hash, code);
            return inviteView(invites.saveAndFlush(invite), code);
        });
    }
    /** Lists case/session pairs for the teacher's own case list without exposing any case content. */
    public List<CaseAssignment> caseAssignments(DoctorAccount d) {
        requireTeacher(d);
        if (assignmentStore == null) return List.of();
        List<Long> ids=cases.findAllByOrderBySortOrderAscIdAsc().stream()
                .filter(c -> Objects.equals(c.getCreatedBy(), d.getId())).map(TrainingCase::getId).toList();
        return assignmentStore.assignmentsForCases(ids).stream().map(a -> new CaseAssignment(a.caseId(),a.inviteId())).toList();
    }
    /** Replaces all session assignments for a case. Only the case author may change it. */
    public TeacherCase updateCaseAssignments(DoctorAccount d, Long caseId, CaseAssignmentUpdate input) {
        requireTeacher(d);
        if (assignmentStore == null) throw new BusinessException("当前环境未启用场次分配");
        if (input == null) throw new BusinessException("请选择可见场次");
        return tx.execute(s -> {
            TrainingCase c=lockCase(caseId);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, c.getCaseCode() + " 是其他老师创建的，只能由创建者分配场次");
            List<Long> ids=input.inviteIds()==null?List.of():input.inviteIds().stream().filter(Objects::nonNull).distinct().toList();
            if (!ids.isEmpty()) {
                long count=ids.stream().filter(id -> invites.existsById(id)).count();
                if (count != ids.size()) throw new BusinessException(404,"部分场次不存在");
            }
            assignmentStore.replace(caseId,ids,d.getId());
            long submitted=attempts.findAll().stream().filter(a -> a.getCaseId().equals(caseId) && a.submitted()).count();
            return teacherView(c,submitted);
        });
    }
    public String exportCsv(DoctorAccount d) {
        requireTeacher(d);
        return exportCsv();
    }
    public String exportCsv() {
        return tx.execute(s -> {
            Map<Long,TrainingCase> caseMap=cases.findAll().stream().collect(Collectors.toMap(TrainingCase::getId,c -> c));
            Map<Long,String> labels=invites.findAll().stream().collect(Collectors.toMap(TrainingInvite::getId,TrainingInvite::getLabel));
            Map<Long,TrainingStudents.Student> people=students.all();
            Map<Long,List<String>> previews=new HashMap<>();
            for(TrainingEvent e:events.findByEventType(PREVIEWED)) if(e.getAttemptId()!=null) previews.computeIfAbsent(e.getAttemptId(),k -> new ArrayList<>()).add(ref(e));
            StringBuilder out=new StringBuilder("\uFEFF");
            out.append(String.join(",","场次","案例编号","案例分类","专栏","分组","题目来源","专题","难度星级","学生编号","作答状态","本案得分率","阶段","条目序号","AI所见","决定","理由","说明",
                    "与答案键一致","本条已看来源数","本案例预览次数","用时秒","自由提问次数","查看问题清单","AI讲解次数")).append("\r\n");
            Map<Long,Long> free=countByAttempt(events.findByEventType(FREE_QUESTION));
            Map<Long,Long> lists=countByAttempt(events.findByEventType("CONSULT_LIST_OPENED"));
            Map<Long,Long> tutor=countByAttempt(events.findByEventType(AI_CALL).stream().filter(e -> {
                String p=Objects.toString(e.getPayloadJson(),"");
                return p.contains("\"EXPLAIN\"") || p.contains("\"FOLLOW_UP\"");
            }).toList());
            List<TrainingAttempt> all=new ArrayList<>(attempts.findAll());
            all.sort(Comparator.comparing(TrainingAttempt::getCaseId).thenComparing(TrainingAttempt::getStudentId));
            for(TrainingAttempt a:all) {
                TrainingCase c=caseMap.get(a.getCaseId());
                if(c==null) continue;
                TrainingStudents.Student who=people.get(a.getStudentId());
                List<Finding> findings=aiFindings(c);
                Map<Integer,AnswerKey> key=answerKey(c).stream().collect(Collectors.toMap(AnswerKey::findingIndex,k -> k,(x,y) -> x));
                List<String> seen=previews.getOrDefault(a.getId(),List.of());
                Set<String> seenSet=new HashSet<>(seen);
                String seconds=a.getSubmittedAt()==null?"":String.valueOf(Duration.between(a.getStartedAt(),a.getSubmittedAt()).toSeconds());
                String tail=String.join(",",csv(seconds),csv(String.valueOf(free.getOrDefault(a.getId(),0L))),
                        csv(String.valueOf(lists.getOrDefault(a.getId(),0L))),csv(String.valueOf(tutor.getOrDefault(a.getId(),0L))));
                Double rate=rateFor(c,a);
                List<String> head=List.of(csv(who==null||who.inviteId()==null?"":labels.getOrDefault(who.inviteId(),"")),csv(c.getCaseCode()),csv(c.getCategory()),
                        csv(TRACKS.get(trackOf(c))),csv(GROUPS.get(trackOf(c)).getOrDefault(groupOf(c),groupOf(c))),csv("LIBRARY".equals(c.getOrigin())?"基础题库":"导师发布"),
                        csv(c.getTopic()==null?"":TOPICS.getOrDefault(c.getTopic(),c.getTopic())),csv(c.getDifficulty()==null?"":String.valueOf(c.getDifficulty())),
                        csv(who==null?String.valueOf(a.getStudentId()):who.username()),csv(a.getStatus()),csv(rate==null?"":String.format(Locale.ROOT,"%.4f",rate)));
                if(c.hasStages()) stagedRows(out,head,c,a,seen.size(),tail);
                for(TrainingAnswer x:answers.findByAttemptIdOrderByFindingIndexAsc(a.getId())) {
                    Finding f=x.getFindingIndex()<findings.size()?findings.get(x.getFindingIndex()):null;
                    AnswerKey k=key.get(x.getFindingIndex());
                    long seenRefs=f==null||f.sourceRefs()==null?0:f.sourceRefs().stream().filter(seenSet::contains).count();
                    out.append(String.join(",",head)).append(",").append(String.join(",",
                            csv(c.isStaged()?"3 结果判断":"所见判断"),csv(String.valueOf(x.getFindingIndex()+1)),
                            csv(f==null?"":f.structure()+"："+f.description()),csv(x.getDecision()),csv(String.join("|",reasons(x))),
                            csv(Objects.toString(x.getNote(),"")),csv(k==null?"":k.expected().equals(x.getDecision())?"是":"否"),
                            csv(String.valueOf(seenRefs)),csv(String.valueOf(seen.size())),tail)).append("\r\n");
                }
            }
            return out.toString();
        });
    }
    private static Map<Long,Long> countByAttempt(List<TrainingEvent> list) {
        return list.stream().filter(e -> e.getAttemptId()!=null).collect(Collectors.groupingBy(TrainingEvent::getAttemptId,Collectors.counting()));
    }

    // ---------- admin supervision ----------

    public AdminOverview adminOverview() {
        return tx.execute(s -> {
            List<TrainingCase> all=cases.findAll();
            List<TrainingAttempt> tries=attempts.findAll();
            LocalDateTime now=LocalDateTime.now(), weekAgo=now.minusDays(7);
            Map<String,Long> byStatus=new LinkedHashMap<>();
            for(String st:List.of("DRAFT","PUBLISHED","RETIRED")) byStatus.put(st,all.stream().filter(c -> st.equals(c.getStatus())).count());
            Map<String,Long> byType=new LinkedHashMap<>();
            for(String t:List.of("EXAM_FINDINGS","STAGED","LAB_READING")) byType.put(t,all.stream().filter(c -> t.equals(c.getCaseType())).count());
            long awaiting=all.stream().filter(c -> c.hasStages() && "DRAFT".equals(c.getStatus()) && c.getPrivacyConfirmedAt()==null).count();
            TrainingStudents.Counts people=students.counts();
            long active=invites.findAll().stream().filter(i -> Boolean.TRUE.equals(i.getEnabled()) && i.getExpiresAt().isAfter(now)
                    && i.getUsedCount()<i.getMaxUses()).count();
            return new AdminOverview(byStatus,byType,awaiting,people.total(),people.enabled(),tries.size(),
                    tries.stream().filter(TrainingAttempt::submitted).count(),
                    tries.stream().filter(a -> a.submitted() && a.getSubmittedAt()!=null && a.getSubmittedAt().isAfter(weekAgo)).count(),active,
                    events.countByEventTypeAndCreatedAtAfter(AI_CALL,weekAgo));
        });
    }
    public List<AdminCase> adminCases() {
        return tx.execute(s -> {
            List<TrainingAttempt> tries=attempts.findAll();
            Map<Long,Long> started=tries.stream().collect(Collectors.groupingBy(TrainingAttempt::getCaseId,Collectors.counting()));
            Map<Long,Long> submitted=tries.stream().filter(TrainingAttempt::submitted).collect(Collectors.groupingBy(TrainingAttempt::getCaseId,Collectors.counting()));
            Map<Long,String> names=students.doctorNames();
            return cases.findAllByOrderBySortOrderAscIdAsc().stream().map(c -> adminView(c,names,started.getOrDefault(c.getId(),0L),
                    submitted.getOrDefault(c.getId(),0L))).toList();
        });
    }
    /** Admins can only take a published case offline; editing stays with the authoring doctor. */
    public AdminCase retireCase(Long id) {
        return tx.execute(s -> {
            TrainingCase c=cases.findById(id).orElseThrow(() -> new BusinessException(404,"案例不存在"));
            if(!"PUBLISHED".equals(c.getStatus())) throw new BusinessException("只有已发布的案例可以下线");
            c.state("RETIRED");
            List<TrainingAttempt> tries=attempts.findAll().stream().filter(a -> a.getCaseId().equals(id)).toList();
            return adminView(c,students.doctorNames(),tries.size(),tries.stream().filter(TrainingAttempt::submitted).count());
        });
    }
    private static AdminCase adminView(TrainingCase c,Map<Long,String> names,long started,long submitted) {
        return new AdminCase(c.getId(),c.getCaseCode(),c.getTitle(),c.getCaseType(),c.getCategory(),c.getProvenanceType(),c.getStatus(),
                c.getCreatedBy(),names.get(c.getCreatedBy()),c.getPublishedAt(),c.getPrivacyConfirmedBy(),
                c.getPrivacyConfirmedBy()==null?null:names.get(c.getPrivacyConfirmedBy()),c.getPrivacyConfirmedAt(),started,submitted,c.getUpdatedAt());
    }

    // ---------- staged helpers ----------

    /** Stage 1 impression, stage 2 one row per picked or required item, stage 3 lab rows (finding rows are written by the caller). */
    private void stagedRows(StringBuilder out,List<String> head,TrainingCase c,TrainingAttempt a,int previews,String tail) {
        Map<Integer,TrainingStageAnswer> mine=stageAnswers.findByAttemptIdOrderByStageNoAsc(a.getId()).stream()
                .collect(Collectors.toMap(TrainingStageAnswer::getStageNo,x -> x,(x,y) -> x));
        java.util.function.Consumer<List<String>> row=cells -> out.append(String.join(",",head)).append(",")
                .append(cells.stream().map(TrainingService::csv).collect(Collectors.joining(","))).append(",")
                .append(csv("")).append(",").append(csv(String.valueOf(previews))).append(",").append(tail).append("\r\n");
        for(TrainingCaseStage st:stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
            TrainingStageAnswer x=mine.get(st.getStageNo());
            String state=x==null?"未作答":x.submitted()?"已提交":"草稿";
            switch(st.getStageType()) {
                case "CONSULT" -> {
                    ConsultAnswer ans=x==null?new ConsultAnswer(null):decode(x.getAnswerJson(),new TypeReference<ConsultAnswer>(){});
                    row.accept(List.of("1 问诊","1","初步判断",state,"",Objects.toString(ans.impression(),""),""));
                    ConsultContent content=decode(st.getContentJson(),new TypeReference<ConsultContent>(){});
                    if(content.interactive()) {
                        List<String> asked=Objects.requireNonNullElse(ans.asked(),List.<String>of());
                        Set<String> keys=new HashSet<>(Objects.requireNonNullElse(decode(st.getKeyJson(),new TypeReference<ConsultKey>(){}).keyQuestions(),List.<String>of()));
                        int n=1;
                        for(ConsultQuestion q:content.questions()) {
                            boolean isKey=keys.contains(q.id()), didAsk=asked.contains(q.id());
                            if(!didAsk && !isKey) continue;
                            // detail = order in which it was asked; match = whether a key question was covered
                            row.accept(List.of("1 问诊",String.valueOf(++n),q.category()+"："+q.prompt(),didAsk?"已问":"未问",
                                    didAsk?"第"+(asked.indexOf(q.id())+1)+"问":"",isKey?"关键问题":"",isKey?(didAsk?"是":"否"):""));
                        }
                    }
                }
                case "ORDER" -> {
                    Map<String,OrderOption> options=decode(st.getContentJson(),new TypeReference<OrderContent>(){}).options().stream()
                            .collect(Collectors.toMap(OrderOption::code,o -> o,(p,q) -> p));
                    Map<String,OrderPick> picks=x==null?Map.of():Objects.requireNonNullElse(decode(x.getAnswerJson(),new TypeReference<OrderAnswer>(){}).picks(),List.<OrderPick>of())
                            .stream().collect(Collectors.toMap(OrderPick::code,p -> p,(p,q) -> p));
                    int n=0;
                    for(OrderKeyItem k:decode(st.getKeyJson(),new TypeReference<OrderKey>(){}).items()) {
                        OrderPick p=picks.get(k.code());
                        if(p==null && !"REQUIRED".equals(k.level())) continue;
                        OrderOption o=options.get(k.code());
                        String match="OPTIONAL".equals(k.level())?"可选":("REQUIRED".equals(k.level())==(p!=null))?"是":"否";
                        row.accept(List.of("2 开单",String.valueOf(++n),o==null?k.code():o.name()+"（"+("EXAM".equals(o.kind())?"检查":"检验")+"）",
                                p==null?"未开":"已开",p==null?"":Objects.toString(p.reason(),""),"答案键："+k.level(),match));
                    }
                }
                case StagedContracts.LAB -> {
                    LabScript script=scriptOf(st);
                    if(script!=null) {
                        List<LabBlock> labs=decode(st.getContentJson(),new TypeReference<ReadingContent>(){}).labs();
                        Map<String,StepChoice> steps=x==null || x.getAnswerJson()==null?Map.of():LabScripts.steps(decode(x.getAnswerJson(),new TypeReference<ReadingAnswer>(){}))
                                .stream().collect(Collectors.toMap(StepChoice::node,v -> v,(p,q) -> p));
                        int n=0;
                        for(LabNode node:script.nodes()) {
                            StepChoice ch=steps.get(node.id());
                            row.accept(List.of("检验判读",String.valueOf(++n),LabScripts.skillOf(node)+"："+node.prompt(),LabScripts.choiceText(node,ch,labs),"",
                                    "答案键："+LabScripts.correctText(node,labs),ch==null?"":String.valueOf(LabScripts.rate(node,ch))));
                        }
                        break;
                    }
                    Map<Integer,String> judged=x==null?Map.of():Objects.requireNonNullElse(decode(x.getAnswerJson(),new TypeReference<ResultAnswer>(){}).labs(),List.<LabJudge>of())
                            .stream().collect(Collectors.toMap(LabJudge::index,LabJudge::flag,(p,q) -> p));
                    Map<Integer,String> key=Objects.requireNonNullElse(decode(st.getKeyJson(),new TypeReference<ReadingKey>(){}).labs(),List.<LabKey>of()).stream()
                            .filter(k -> k.expected()!=null).collect(Collectors.toMap(LabKey::index,LabKey::expected,(p,q) -> p));
                    for(LabBlock b:decode(st.getContentJson(),new TypeReference<ReadingContent>(){}).labs()) for(LabMetric m:b.metrics()) {
                        String flag=judged.get(m.index());
                        row.accept(List.of("检验判读",String.valueOf(m.index()+1),b.itemName()+" "+m.name()+" "+Objects.toString(m.value(),"")+" "+Objects.toString(m.unit(),""),
                                Objects.toString(flag,""),"","",flag==null||key.get(m.index())==null?"":flag.equals(key.get(m.index()))?"是":"否"));
                    }
                }
                case "RESULT" -> {
                    if(usesResultSynthesis(c)) {
                        ResultAnswer ans=x==null || x.getAnswerJson()==null?new ResultAnswer(List.of()):decode(x.getAnswerJson(),new TypeReference<ResultAnswer>(){});
                        row.accept(List.of("3 结果判断","0","综合总结",state,"",Objects.toString(ans.summary(),""),"UNSCORABLE"));
                        // Retain every evidence row without interpreting absent range judgments as errors.
                        for(LabBlock b:decode(st.getContentJson(),new TypeReference<ResultContent>(){}).labs()) for(LabMetric m:b.metrics())
                            row.accept(List.of("3 结果资料",String.valueOf(m.index()+1),b.itemName()+" "+m.name()+" "+Objects.toString(m.value(),"")+" "+Objects.toString(m.unit(),""),
                                    state,"","参考范围："+Objects.toString(m.reference(),""),"UNSCORABLE"));
                        break;
                    }
                    Map<Integer,String> judged=x==null?Map.of():Objects.requireNonNullElse(decode(x.getAnswerJson(),new TypeReference<ResultAnswer>(){}).labs(),List.<LabJudge>of())
                            .stream().collect(Collectors.toMap(LabJudge::index,LabJudge::flag,(p,q) -> p));
                    Map<Integer,String> key=decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).labs().stream().filter(k -> k.expected()!=null)
                            .collect(Collectors.toMap(LabKey::index,LabKey::expected,(p,q) -> p));
                    for(LabBlock b:decode(st.getContentJson(),new TypeReference<ResultContent>(){}).labs()) for(LabMetric m:b.metrics()) {
                        String flag=judged.get(m.index());
                        row.accept(List.of("3 检验判断",String.valueOf(m.index()+1),b.itemName()+" "+m.name()+" "+Objects.toString(m.value(),"")+" "+Objects.toString(m.unit(),""),
                                Objects.toString(flag,""),"","",flag==null||key.get(m.index())==null?"":flag.equals(key.get(m.index()))?"是":"否"));
                    }
                }
                default -> {}
            }
        }
    }

    TrainingCase stagedVisible(DoctorAccount d, Long caseId, TrainingAttempt a) {
        TrainingCase c=visible(d,caseId,a);
        if(!c.hasStages()) throw new BusinessException("该案例不是分阶段案例");
        return c;
    }
    /** The only stage a student may write to: the current one of an unfinished attempt. */
    TrainingCaseStage openStage(TrainingCase c,TrainingAttempt a,int stageNo) {
        if(a.submitted()) throw new BusinessException("已提交，答案不能再修改");
        if(stageNo>a.getCurrentStage()) throw new BusinessException(403,"请先完成上一阶段");
        if(stageNo<a.getCurrentStage()) throw new BusinessException("该阶段已提交，不能再修改");
        return stages.findByCaseIdAndStageNo(c.getId(),stageNo).orElseThrow(() -> new BusinessException(404,"阶段不存在"));
    }
    /** LOCKED stages carry no content; the key and score of a stage are only included once it was submitted. */
    StagedDetail stagedDetail(TrainingCase c,TrainingAttempt a) {
        boolean done=a!=null && a.submitted();
        Map<Integer,TrainingStageAnswer> mine=a==null?Map.of():stageAnswers.findByAttemptIdOrderByStageNoAsc(a.getId()).stream()
                .collect(Collectors.toMap(TrainingStageAnswer::getStageNo,x -> x,(x,y) -> x));
        List<StageView> views=new ArrayList<>();
        for(TrainingCaseStage st:stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
            TrainingStageAnswer x=mine.get(st.getStageNo());
            boolean submitted=done || (x!=null && x.submitted());
            boolean open=a!=null && !submitted && st.getStageNo()==a.getCurrentStage();
            if(!submitted && !open) { views.add(new StageView(st.getStageNo(),st.getStageType(),"LOCKED",null,null,null,null,null)); continue; }
            Object key=null;
            if(submitted) key="RESULT".equals(st.getStageType())
                    ? new ResultKeyView(answerKey(c),decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).labs(),
                            decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).teacherFindings(),
                            decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).summary(),decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).rationale())
                    : tree(st.getKeyJson());
            LabScript script=scriptOf(st);
            JsonNode content="CONSULT".equals(st.getStageType())?consultView(st.getContentJson(),x,submitted,
                    "AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()))
                    // a scripted reading is served as a server-built view: ranges blanked while hidden, only answered steps' feedback
                    :script!=null?json.valueToTree(LabScripts.view(decode(st.getContentJson(),new TypeReference<ReadingContent>(){}),script,
                            x==null || x.getAnswerJson()==null?null:decode(x.getAnswerJson(),new TypeReference<ReadingAnswer>(){}),c.getDifficulty(),submitted))
                    :tree(st.getContentJson());
            views.add(new StageView(st.getStageNo(),st.getStageType(),submitted?"SUBMITTED":"OPEN",content,
                    x==null?null:tree(x.getAnswerJson()),key,x==null||x.getScoreJson()==null?null:tree(x.getScoreJson()),x==null?null:x.getSubmittedAt()));
        }
        boolean atResult=a!=null && (done || a.getCurrentStage()>=StagedContracts.RESULT);
        List<AnswerView> saved=!atResult?List.of():answers.findByAttemptIdOrderByFindingIndexAsc(a.getId()).stream()
                .map(x -> new AnswerView(x.getFindingIndex(),x.getDecision(),reasons(x),x.getNote(),x.getAnsweredAt())).toList();
        return new StagedDetail(c.getId(),c.getCaseCode(),c.getTitle(),c.getCategory(),c.getProvenanceType(),null,null,
                a==null?"NOT_STARTED":a.getStatus(),a==null?0:a.getCurrentStage(),a==null?null:a.getStartedAt(),a==null?null:a.getSubmittedAt(),
                views,saved,atResult?previewedRefs(a.getId()):List.of(),done?c.getDisagreementNote():null,
                done?c.getTopic():null,c.getDifficulty(),done?rateFor(c,a):null,done?pointsOf(c,a):null,trackOf(c),groupOf(c),c.getOrigin());
    }
    /** Validates a draft answer against the stage content and returns the normalized form that is stored. */
    private Object cleanAnswer(TrainingCaseStage stage,JsonNode body) {
        if(body==null || !body.isObject()) throw new BusinessException("答案格式无效");
        return switch(stage.getStageType()) {
            case "CONSULT" -> new ConsultAnswer(opt(convert(body,ConsultAnswer.class).impression(),1000,"初步判断"));
            case "ORDER" -> {
                Set<String> codes=decode(stage.getContentJson(),new TypeReference<OrderContent>(){}).options().stream().map(OrderOption::code).collect(Collectors.toSet());
                List<OrderPick> picks=Objects.requireNonNullElse(convert(body,OrderAnswer.class).picks(),List.<OrderPick>of());
                Set<String> seen=new HashSet<>();
                List<OrderPick> clean=new ArrayList<>();
                for(OrderPick p:picks) {
                    if(p==null || !codes.contains(p.code())) throw new BusinessException("所选项目不在本案例的开单范围内");
                    if(!seen.add(p.code())) continue;
                    clean.add(new OrderPick(p.code(),opt(p.reason(),200,"开单理由")));
                }
                yield new OrderAnswer(clean);
            }
            case "RESULT", StagedContracts.LAB -> {
                int total=StagedContracts.LAB.equals(stage.getStageType())
                        ? labTotal(decode(stage.getContentJson(),new TypeReference<ReadingContent>(){}).labs())
                        : labTotal(decode(stage.getContentJson(),new TypeReference<ResultContent>(){}));
                Map<Integer,LabJudge> clean=new TreeMap<>();
                for(LabJudge j:Objects.requireNonNullElse(convert(body,ResultAnswer.class).labs(),List.<LabJudge>of())) {
                    if(j==null || j.index()<0 || j.index()>=total) throw new BusinessException("检验指标序号无效");
                    if(!StagedContracts.LAB_FLAGS.contains(Objects.toString(j.flag(),""))) throw new BusinessException("检验判断只能是正常、偏高或偏低");
                    clean.put(j.index(),j);
                }
                yield new ResultAnswer(new ArrayList<>(clean.values()),
                        "RESULT".equals(stage.getStageType())?opt(convert(body,ResultAnswer.class).summary(),3000,"综合总结"):null);
            }
            default -> throw new IllegalStateException(stage.getStageType());
        };
    }
    List<String> askedIds(Long attemptId) {
        List<String> asked=stageAnswers.findByAttemptIdAndStageNo(attemptId,StagedContracts.CONSULT).map(this::askedOf).orElse(null);
        return asked==null?List.of():asked;
    }
    private List<String> askedOf(TrainingStageAnswer row) {
        if(row.getAnswerJson()==null) return null;
        return decode(row.getAnswerJson(),new TypeReference<ConsultAnswer>(){}).asked();
    }
    /**
     * Fictional and public-dataset cases keep the active-questioning mask. A patient-authorized de-identified case is
     * already approved for internal text teaching, so its complete de-identified dialogue is shown as a transcript from
     * the first stage. The case still requires the student's clinical synthesis before moving on.
     */
    private JsonNode consultView(String contentJson,TrainingStageAnswer x,boolean submitted,boolean authorizedDialogue) {
        ConsultContent c=decode(contentJson,new TypeReference<ConsultContent>(){});
        if(submitted || !c.interactive() || authorizedDialogue) return tree(contentJson);
        Set<String> asked=new HashSet<>(x==null?List.of():Objects.requireNonNullElse(askedOf(x),List.<String>of()));
        // follow-up questions appear only once a question that unlocks them was asked; after itself is never sent
        List<ConsultQuestion> qs=c.questions().stream().filter(q -> q.unlocked(asked))
                .map(q -> new ConsultQuestion(q.id(),q.category(),q.prompt(),asked.contains(q.id())?q.answer():null)).toList();
        return json.valueToTree(new ConsultContent(c.age(),c.gender(),c.allergyHistory(),c.chiefComplaint(),null,null,null,qs,c.triageSummary(),null));
    }
    static ConsultScore scoreConsult(ConsultContent content,ConsultKey key,ConsultAnswer answer) {
        Set<String> ids=content.questions().stream().map(ConsultQuestion::id).collect(Collectors.toSet());
        Set<String> asked=new LinkedHashSet<>(Objects.requireNonNullElse(answer.asked(),List.<String>of()));
        asked.retainAll(ids);
        List<String> keys=Objects.requireNonNullElse(key.keyQuestions(),List.<String>of()).stream().filter(ids::contains).toList();
        List<String> missed=keys.stream().filter(k -> !asked.contains(k)).toList();
        return new ConsultScore(ids.size(),asked.size(),keys.size(),keys.size()-missed.size(),missed);
    }
    private static List<ConsultQuestion> validateQuestions(List<ConsultQuestion> questions) {
        if(questions==null || questions.isEmpty()) return null;
        if(questions.size()>StagedContracts.MAX_QUESTIONS) throw new BusinessException("问诊问题最多"+StagedContracts.MAX_QUESTIONS+"个");
        Set<String> seen=new HashSet<>();
        List<ConsultQuestion> out=new ArrayList<>();
        for(ConsultQuestion q:questions) {
            if(q==null) throw new BusinessException("问诊问题格式无效");
            String id=Objects.toString(q.id(),"").strip();
            if(!id.matches("[A-Za-z0-9_-]{1,32}") || !seen.add(id)) throw new BusinessException("问诊问题编号无效或重复："+id);
            if(!StagedContracts.QUESTION_CATEGORIES.contains(Objects.toString(q.category(),""))) throw new BusinessException("问诊问题分类只能是问诊或查体");
            String prompt=opt(q.prompt(),100,"问题");
            String answer=opt(q.answer(),1000,"回答");
            if(prompt==null || answer==null) throw new BusinessException("问题 "+id+" 的提问和回答都要填写");
            List<String> after=q.after()==null?List.of():q.after().stream().filter(Objects::nonNull).map(String::strip).distinct().toList();
            if(after.contains(id)) throw new BusinessException("问题 "+id+" 不能由自己解锁");
            out.add(new ConsultQuestion(id,q.category(),prompt,answer,after.isEmpty()?null:after));
        }
        for(ConsultQuestion q:out) for(String p:Objects.requireNonNullElse(q.after(),List.<String>of()))
            if(!seen.contains(p)) throw new BusinessException("问题 "+q.id()+" 的解锁条件 "+p+" 不存在");
        // every question must be reachable from the opening ones
        Set<String> reached=new HashSet<>();
        boolean grew=true;
        while(grew) {
            grew=false;
            for(ConsultQuestion q:out) if(!reached.contains(q.id()) && q.unlocked(reached)) { reached.add(q.id()); grew=true; }
        }
        if(reached.isEmpty()) throw new BusinessException("至少要有一个不需解锁的起始问题");
        List<String> stuck=out.stream().map(ConsultQuestion::id).filter(i -> !reached.contains(i)).toList();
        if(!stuck.isEmpty()) throw new BusinessException("以下问题永远无法解锁："+String.join("、",stuck));
        return out;
    }
    static OrderScore scoreOrder(OrderKey key,OrderAnswer answer) {
        Map<String,String> level=key.items().stream().collect(Collectors.toMap(OrderKeyItem::code,OrderKeyItem::level,(x,y) -> x));
        Set<String> picked=answer.picks().stream().map(OrderPick::code).collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> required=key.items().stream().filter(i -> "REQUIRED".equals(i.level())).map(OrderKeyItem::code).toList();
        List<String> missed=required.stream().filter(r -> !picked.contains(r)).toList();
        List<String> unnecessary=picked.stream().filter(p -> "UNNECESSARY".equals(level.getOrDefault(p,"UNNECESSARY"))).toList();
        List<String> optional=picked.stream().filter(p -> "OPTIONAL".equals(level.get(p))).toList();
        return new OrderScore(required.size(),required.size()-missed.size(),missed,unnecessary,optional);
    }
    private ResultScore scoreResult(TrainingCase c,TrainingAttempt a,ResultKey key,ResultAnswer answer,int labTotal) {
        int findingMatched=findingMatched(c,a);
        return new ResultScore(aiFindings(c).size(),findingMatched,labTotal,labMatched(key.labs(),answer.labs()));
    }
    static int labMatched(List<LabKey> key,List<LabJudge> judges) {
        Map<Integer,String> labKey=Objects.requireNonNullElse(key,List.<LabKey>of()).stream().filter(k -> k.expected()!=null)
                .collect(Collectors.toMap(LabKey::index,LabKey::expected,(x,y) -> x));
        return (int)judges.stream().filter(j -> j.flag().equals(labKey.get(j.index()))).count();
    }
    private int findingMatched(TrainingCase c,TrainingAttempt a) {
        Map<Integer,String> expected=answerKey(c).stream().collect(Collectors.toMap(AnswerKey::findingIndex,AnswerKey::expected,(x,y) -> x));
        return (int)answers.findByAttemptIdOrderByFindingIndexAsc(a.getId()).stream()
                .filter(x -> x.getDecision()!=null && x.getDecision().equals(expected.get(x.getFindingIndex()))).count();
    }

    // ---------- challenge scoring ----------

    static boolean usesResultSynthesis(TrainingCase c) {
        return c.isStaged() && "AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType());
    }

    /** Single-exam case: share of findings whose accept/reject decision matches the key. */
    private double findingRate(TrainingCase c,TrainingAttempt a) {
        int total=aiFindings(c).size();
        return total==0?0:(double)findingMatched(c,a)/total;
    }
    /** Consult 30 / order 30 / result 40. Without key questions the consult weight is redistributed 3:4. The impression is not scored. */
    static double stagedRate(ConsultScore consult,OrderScore order,ResultScore result) {
        double o=orderRate(order), r=resultRate(result);
        if(result!=null && "UNSCORABLE".equals(result.assessment())) {
            if(consult==null || consult.keyTotal()==0) return o;
            return (W_CONSULT*consult.keyAsked()/consult.keyTotal()+W_ORDER*o)/(W_CONSULT+W_ORDER);
        }
        if(consult==null || consult.keyTotal()==0) return (W_ORDER*o+W_RESULT*r)/(W_ORDER+W_RESULT);
        return W_CONSULT*consult.keyAsked()/consult.keyTotal()+W_ORDER*o+W_RESULT*r;
    }
    static double orderRate(OrderScore s) {
        if(s==null) return 0;
        double hit=s.requiredTotal()==0?1:(double)s.requiredHit()/s.requiredTotal();
        return Math.max(0,hit-UNNECESSARY_PENALTY*Objects.requireNonNullElse(s.unnecessaryPicked(),List.<String>of()).size());
    }
    static double resultRate(ResultScore s) {
        if(s==null) return 0;
        int total=s.findingTotal()+s.labTotal();
        return total==0?1:(double)(s.findingMatched()+s.labMatched())/total;
    }
    static int points(double rate,int stars) { return (int)Math.round(rate*stars*POINTS_PER_STAR); }
    private static double round4(double v) { return Math.round(v*10000)/10000.0; }
    private <T>T storedScore(TrainingAttempt a,int stageNo,Class<T> type) {
        return stageAnswers.findByAttemptIdAndStageNo(a.getId(),stageNo).map(TrainingStageAnswer::getScoreJson)
                .map(x -> json.convertValue(tree(x),type)).orElse(null);
    }
    /** Stored at submit time; attempts submitted before V51 are recomputed from their saved answers and stage scores. */
    Double rateFor(TrainingCase c,TrainingAttempt a) {
        if(a==null || !a.submitted()) return null;
        if(a.getScoreRate()!=null) return a.getScoreRate().doubleValue();
        double rate=c.isLabReading()?labReadingRate(c,a)
                :c.isStaged()?stagedRate(storedScore(a,StagedContracts.CONSULT,ConsultScore.class),
                storedScore(a,StagedContracts.ORDER,OrderScore.class),storedScore(a,StagedContracts.RESULT,ResultScore.class)):findingRate(c,a);
        return round4(rate);
    }
    private double labReadingRate(TrainingCase c,TrainingAttempt a) {
        boolean scripted=stages.findByCaseIdAndStageNo(c.getId(),LAB_STAGE).map(this::scriptOf).isPresent();
        if(!scripted) return resultRate(storedScore(a,LAB_STAGE,ResultScore.class));
        ReadingScore s=storedScore(a,LAB_STAGE,ReadingScore.class);
        return s==null?0:s.rate();
    }
    private Integer pointsOf(TrainingCase c,TrainingAttempt a) {
        Double rate=rateFor(c,a);
        return rate==null || c.getDifficulty()==null?null:points(rate,c.getDifficulty());
    }
    /** Unset topics are listed under GENERAL so a published case never disappears from the student list. */
    private static String topicOf(TrainingCase c) { return c.getTopic()==null?"GENERAL":c.getTopic(); }
    private static String requireTopic(String topic) {
        if(!TOPICS.containsKey(topic)) throw new BusinessException("专题无效");
        return topic;
    }
    private static String topicOrNull(String topic) { return topic==null || topic.isBlank()?null:requireTopic(topic); }
    /** The track follows from the case type: staged cases are clinical, single-exam cases go by their AI profile. */
    static String trackOf(TrainingCase c) {
        if(c.isStaged()) return "CLINICAL";
        if(c.isLabReading()) return "LAB";
        return "ECG_12LEAD".equals(c.getProfile())?"ECG":"IMAGING";
    }
    /** Ungrouped cases are listed under OTHER so a published case never disappears from the student list. */
    static String groupOf(TrainingCase c) {
        String g=c.getGroupCode();
        return g!=null && GROUPS.get(trackOf(c)).containsKey(g)?g:OTHER_GROUP;
    }
    /** Single-exam cases are grouped by profile when the profile is one of the track's groups. */
    private static String defaultGroup(String track,String profile) {
        return profile!=null && GROUPS.get(track).containsKey(profile)?profile:null;
    }
    private static String requireTrack(String track) {
        if(!TRACKS.containsKey(track)) throw new BusinessException("专栏无效");
        return track;
    }
    private static String requireGroup(String track,String group) {
        if(!GROUPS.get(track).containsKey(group)) throw new BusinessException("分组不属于该专栏");
        return group;
    }
    private static String fail(String message) { throw new BusinessException(message); }
    /** Teacher-published cases count as new for {@link #FRESH_DAYS} days; library cases never do. */
    static boolean fresh(TrainingCase c) {
        return "TEACHER".equals(c.getOrigin()) && c.getPublishedAt()!=null && c.getPublishedAt().isAfter(LocalDateTime.now().minusDays(FRESH_DAYS));
    }
    /** Structure and teacher keys only; the snapshot is already de-identified. Capped so one case cannot flood the prompt. */
    private String difficultyFeatures(TrainingCase c) {
        Map<String,Object> f=new LinkedHashMap<>();
        f.put("caseType",c.getCaseType()); f.put("trapCategory",c.getCategory()); f.put("profile",c.getProfile());
        f.put("track",trackOf(c));
        f.put("allowedTopics",TOPICS.keySet());
        f.put("allowedGroups",GROUPS.get(trackOf(c)).keySet());
        Map<Integer,AnswerKey> key=answerKey(c).stream().collect(Collectors.toMap(AnswerKey::findingIndex,k -> k,(x,y) -> x));
        List<Finding> findings=aiFindings(c);
        List<Map<String,Object>> fs=new ArrayList<>();
        for(int i=0;i<findings.size();i++) {
            Finding x=findings.get(i); AnswerKey k=key.get(i);
            Map<String,Object> m=new LinkedHashMap<>();
            m.put("aiFinding",x.structure()+"："+x.description()+" "+Objects.toString(x.measurement(),""));
            m.put("teacherExpected",k==null?null:k.expected()); m.put("keyReasons",k==null?null:k.keyReasons()); m.put("note",k==null?null:k.note());
            fs.add(m);
        }
        f.put("aiFindings",fs);
        if(c.hasStages()) for(TrainingCaseStage st:stages.findByCaseIdOrderByStageNoAsc(c.getId())) switch(st.getStageType()) {
            case StagedContracts.LAB -> {
                ReadingContent x=decode(st.getContentJson(),new TypeReference<ReadingContent>(){});
                ReadingKey rk=decode(st.getKeyJson(),new TypeReference<ReadingKey>(){});
                Map<Integer,LabKey> k=Objects.requireNonNullElse(rk.labs(),List.<LabKey>of()).stream().collect(Collectors.toMap(LabKey::index,l -> l,(p,q) -> p));
                f.put("scene",Objects.toString(x.age(),"")+"岁 "+Objects.toString(x.gender(),"")+" "+Objects.toString(x.context(),""));
                f.put("labs",labLines(x.labs(),k));
                f.put("teacherNote",rk.note());
                if(x.priors()!=null) f.put("priors",x.priors().stream().map(p -> p.label()+"："+labLines(p.labs(),Map.of())).toList());
                if(rk.script()!=null) {
                    f.put("scriptKind",rk.script().kind());
                    f.put("rangeMode",LabScripts.rangeMode(c.getDifficulty()));
                    f.put("steps",rk.script().nodes().stream().map(n -> LabScripts.skillOf(n)+"（"+n.type()+"）："+n.prompt()
                            +" 答案："+LabScripts.correctText(n,x.labs())+(n.options()==null?"":" 选项"+n.options().size()+"个")).toList());
                }
            }
            case "CONSULT" -> {
                ConsultContent x=decode(st.getContentJson(),new TypeReference<ConsultContent>(){});
                ConsultKey k=decode(st.getKeyJson(),new TypeReference<ConsultKey>(){});
                Set<String> keys=new HashSet<>(Objects.requireNonNullElse(k.keyQuestions(),List.<String>of()));
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("chiefComplaint",x.chiefComplaint()); m.put("activeQuestioning",x.interactive());
                if(x.interactive()) {
                    m.put("questionTotal",x.questions().size());
                    m.put("keyQuestions",x.questions().stream().filter(q -> keys.contains(q.id())).map(q -> q.prompt()+" → "+q.answer()).toList());
                } else m.put("fullHistoryShown",List.of(Objects.toString(x.presentIllness(),""),Objects.toString(x.pastHistory(),""),Objects.toString(x.physicalExam(),"")));
                m.put("teacherImpression",k.impression()); m.put("teacherNote",k.note());
                f.put("stage1",m);
            }
            case "ORDER" -> {
                Map<String,String> names=decode(st.getContentJson(),new TypeReference<OrderContent>(){}).options().stream()
                        .collect(Collectors.toMap(OrderOption::code,OrderOption::name,(x,y) -> x));
                OrderKey k=decode(st.getKeyJson(),new TypeReference<OrderKey>(){});
                Map<String,Object> m=new LinkedHashMap<>();
                m.put("optionTotal",names.size());
                for(String level:List.of("REQUIRED","OPTIONAL","UNNECESSARY")) m.put(level,k.items().stream().filter(i -> level.equals(i.level()))
                        .map(i -> names.getOrDefault(i.code(),i.code())+(i.reason()==null?"":"（"+i.reason()+"）")).toList());
                m.put("teacherNote",k.note());
                f.put("stage2",m);
            }
            case "RESULT" -> {
                ResultContent x=decode(st.getContentJson(),new TypeReference<ResultContent>(){});
                Map<Integer,LabKey> k=decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).labs().stream().collect(Collectors.toMap(LabKey::index,l -> l,(p,q) -> p));
                f.put("stage3Labs",labLines(x.labs(),k));
            }
            default -> {}
        }
        String text=encode(f);
        return text.length()>12000?text.substring(0,12000):text;
    }

    private static List<String> labLines(List<LabBlock> blocks,Map<Integer,LabKey> k) {
        List<String> labs=new ArrayList<>();
        for(LabBlock b:Objects.requireNonNullElse(blocks,List.<LabBlock>of())) for(LabMetric m:b.metrics()) {
            LabKey lk=k.get(m.index());
            labs.add(b.itemName()+" "+m.name()+" "+Objects.toString(m.value(),"")+" "+Objects.toString(m.unit(),"")+" 参考"+Objects.toString(m.reference(),"")
                    +" 答案"+(lk==null?"":Objects.toString(lk.expected(),""))+(lk==null||lk.note()==null?"":" "+lk.note()));
        }
        return labs;
    }
    private void requireFindingsComplete(TrainingAttempt a,TrainingCase c) {
        Map<Integer,TrainingAnswer> saved=answers.findByAttemptIdOrderByFindingIndexAsc(a.getId()).stream()
                .collect(Collectors.toMap(TrainingAnswer::getFindingIndex,x -> x));
        int total=aiFindings(c).size();
        for(int i=0;i<total;i++) {
            TrainingAnswer x=saved.get(i);
            if(x==null) throw new BusinessException("还有第"+(i+1)+"条所见未作答");
            if("REJECT".equals(x.getDecision()) && reasons(x).isEmpty()) throw new BusinessException("第"+(i+1)+"条选择拒绝时至少选一个理由");
        }
    }
    /** Items missing from the key count as UNNECESSARY, so the stored key always covers every option. */
    private static OrderKey validateOrderKey(OrderKey key,OrderContent content) {
        if(key==null) throw new BusinessException("开单答案键为空");
        Map<String,OrderKeyItem> given=new HashMap<>();
        for(OrderKeyItem i:Objects.requireNonNullElse(key.items(),List.<OrderKeyItem>of())) {
            if(i==null || given.put(i.code(),i)!=null) throw new BusinessException("开单答案键项目重复");
            if(!StagedContracts.LEVELS.contains(Objects.toString(i.level(),""))) throw new BusinessException("开单答案键须标明必开、可选或不必要");
            if(Objects.toString(i.reason(),"").length()>200) throw new BusinessException("开单理由最多200字");
        }
        Set<String> codes=content.options().stream().map(OrderOption::code).collect(Collectors.toSet());
        if(!codes.containsAll(given.keySet())) throw new BusinessException("开单答案键包含不在范围内的项目");
        List<OrderKeyItem> items=content.options().stream().map(o -> {
            OrderKeyItem i=given.get(o.code());
            return i==null?new OrderKeyItem(o.code(),"UNNECESSARY",null):new OrderKeyItem(o.code(),i.level(),i.reason()==null||i.reason().isBlank()?null:i.reason().strip());
        }).toList();
        return new OrderKey(items,opt(key.note(),1000,"说明"));
    }
    private static List<LabKey> validateLabKey(List<LabKey> key,int total,boolean complete) {
        Map<Integer,LabKey> clean=new TreeMap<>();
        for(LabKey k:Objects.requireNonNullElse(key,List.<LabKey>of())) {
            if(k==null || k.index()<0 || k.index()>=total || clean.containsKey(k.index())) throw new BusinessException("检验答案键序号无效或重复");
            if(k.expected()!=null && !StagedContracts.LAB_FLAGS.contains(k.expected())) throw new BusinessException("检验答案键只能是正常、偏高或偏低");
            clean.put(k.index(),new LabKey(k.index(),k.expected(),opt(k.note(),500,"检验答案说明")));
        }
        if(complete) for(int i=0;i<total;i++) if(clean.get(i)==null || clean.get(i).expected()==null)
            throw new BusinessException("发布前请为第"+(i+1)+"项检验指标填写答案");
        return new ArrayList<>(clean.values());
    }
    /** Asks the other clinical teachers to sign, once the case is otherwise ready to publish. */
    public TrainingMedicalReview.Notice requestMedicalReview(DoctorAccount d, Long id) {
        requireTeacher(d);
        return tx.execute(s -> {
            TrainingCase c = lockCase(id);
            if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能为自己创建的案例申请审核");
            if (!"DRAFT".equals(c.getStatus())) throw new BusinessException("只有草稿可以申请医学审核");
            if (!"AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) throw new BusinessException("这个案例不需要其他教师的医学审核");
            if (medicalReview != null && medicalReview.approved(c.getId())) return new TrainingMedicalReview.Notice(false, null);
            validateKey(answerKey(c), aiFindings(c).size(), true);
            requireCaseAssignments(c);
            if (c.getTopic() == null || c.getDifficulty() == null) throw new BusinessException("发布前请选择专题和难度星级");
            if ((c.getGroupCode() != null ? c.getGroupCode() : defaultGroup(trackOf(c), c.getProfile())) == null)
                throw new BusinessException("发布前请选择分组");
            try {
                requirePublishable(c);
            } catch (BusinessException ex) {
                if (ex.getMessage() == null || !ex.getMessage().contains("其他教师的医学审核")) throw ex;
                if (medicalReview == null) throw ex;
                return medicalReview.notifyReviewers(d, c.getId());
            }
            return new TrainingMedicalReview.Notice(false, null);
        });
    }

    private TrainingMedicalReview.AuthorView reviewFor(TrainingCase c) {
        if (medicalReview == null || !"AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) return null;
        return medicalReview.authorView(c.getId());
    }

    /** Every case type: provenance type, no privacy hits and a confirmation; then the stage keys of staged and lab-reading cases. */
    private void requirePublishable(TrainingCase c) {
        if(!StagedContracts.PROVENANCE_TYPES.contains(Objects.toString(c.getProvenanceType(),""))) throw new BusinessException("请选择数据来源类型");
        if("AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()) && (c.getPrivacyJson()==null || c.getPrivacyJson().isBlank()))
            throw new BusinessException("真实脱敏案例发布前必须完成隐私扫描");
        List<String> hits=privacyHits(c);
        if(!hits.isEmpty()) throw new BusinessException("以下内容可能含患者身份信息，请先修改："+String.join("、",hits));
        // Keep the privacy gate first so existing teacher workflows receive the
        // actionable confirmation message before the additional media check. A
        // case that has already passed the privacy acknowledgement is then
        // stopped by the dedicated media review gate when needed.
        if(c.getPrivacyConfirmedAt()==null) throw new BusinessException("发布前请确认已核对学生可见内容无可识别信息");
        if(!mediaReviewIssues(c).isEmpty() && c.getMediaReviewConfirmedAt()==null)
            throw new BusinessException("发布前请完成影像媒体人工复核");
        if("AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()) && medicalReview!=null && !medicalReview.approved(c.getId()))
            throw new BusinessException("发布前必须完成其他教师的医学审核");
        if(consentService!=null) consentService.requirePublishable(c);
        for(TrainingCaseStage st:stages.findByCaseIdOrderByStageNoAsc(c.getId())) switch(st.getStageType()) {
            case "CONSULT" -> {
                ConsultKey k=decode(st.getKeyJson(),new TypeReference<ConsultKey>(){});
                if(Objects.toString(k.impression(),"").isBlank()) throw new BusinessException("发布前请填写问诊阶段的教师初步判断");
                ConsultContent content=decode(st.getContentJson(),new TypeReference<ConsultContent>(){});
                if(content.interactive() && !"AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) {
                    Set<String> ids=content.questions().stream().map(ConsultQuestion::id).collect(Collectors.toSet());
                    List<String> keys=Objects.requireNonNullElse(k.keyQuestions(),List.<String>of());
                    if(keys.isEmpty()) throw new BusinessException("发布前请至少标记一个关键问题");
                    for(String q:keys) if(!ids.contains(q)) throw new BusinessException("关键问题 "+q+" 不在问题列表中");
                }
            }
            case "ORDER" -> {
                OrderKey k=validateOrderKey(decode(st.getKeyJson(),new TypeReference<OrderKey>(){}),decode(st.getContentJson(),new TypeReference<OrderContent>(){}));
                if(k.items().stream().noneMatch(i -> "REQUIRED".equals(i.level()))) throw new BusinessException("开单答案键至少要有一项必开");
            }
            case "RESULT" -> validateLabKey(decode(st.getKeyJson(),new TypeReference<ResultKey>(){}).labs(),
                    labTotal(decode(st.getContentJson(),new TypeReference<ResultContent>(){})),true);
            case StagedContracts.LAB -> {
                // new lab readings are published as step scripts only; per-metric keys stay optional teacher notes
                ReadingKey k=decode(st.getKeyJson(),new TypeReference<ReadingKey>(){});
                if(k.script()==null) throw new BusinessException("发布前请编写分步剧本");
                LabScripts.validate(k.script(),labTotal(decode(st.getContentJson(),new TypeReference<ReadingContent>(){}).labs()));
            }
            default -> {}
        }
    }
    /** Paths of student-visible text (content, keys and case texts) that contain one of the source patient's identifiers. */
    private List<String> privacyHits(TrainingCase c) {
        if(c.getPrivacyJson()==null) return List.of();
        Privacy p=decode(c.getPrivacyJson(),new TypeReference<Privacy>(){});
        List<String> out=new ArrayList<>();
        Map<String,String> texts=new LinkedHashMap<>();
        texts.put("标题",c.getTitle()); texts.put("来源说明",c.getProvenance()); texts.put("派生说明",c.getDerivationNote());
        texts.put("分歧说明",c.getDisagreementNote()); texts.put("所见答案键",c.getAnswerKeyJson());
        texts.forEach((label,text) -> { if(TrainingPrivacy.contains(p,text)) out.add(label); });
        out.addAll(TrainingPrivacy.hits(p,"来源资料",tree(c.getSourcesJson())));
        out.addAll(TrainingPrivacy.hits(p,"AI所见",tree(c.getAiFindingsJson())));
        out.addAll(TrainingPrivacy.hits(p,"质量信息",tree(c.getAiQualityJson())));
        out.addAll(TrainingPrivacy.hits(p,"教师所见",tree(c.getTeacherFindingsJson())));
        for(TrainingCaseStage st:stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
            out.addAll(TrainingPrivacy.hits(p,"阶段"+st.getStageNo()+"内容",tree(st.getContentJson())));
            out.addAll(TrainingPrivacy.hits(p,"阶段"+st.getStageNo()+"答案",tree(st.getKeyJson())));
        }
        out.addAll(Objects.requireNonNullElse(p.mediaIssues(),List.<String>of()).stream()
                .filter(issue -> !issue.endsWith("MEDIA_REVIEW_REQUIRED")).toList());
        return out.stream().distinct().toList();
    }
    /** Media with no machine-verifiable text layer needs an explicit teacher check before publication. */
    private List<String> mediaReviewIssues(TrainingCase c) {
        if(c.getPrivacyJson()==null || c.getPrivacyJson().isBlank()) return List.of();
        Privacy p=decode(c.getPrivacyJson(),new TypeReference<Privacy>(){});
        return Objects.requireNonNullElse(p.mediaIssues(),List.<String>of()).stream()
                .filter(issue -> issue.endsWith("MEDIA_REVIEW_REQUIRED"))
                .distinct().toList();
    }
    private List<TeacherStage> teacherStages(TrainingCase c) {
        if(!c.hasStages()) return List.of();
        return stages.findByCaseIdOrderByStageNoAsc(c.getId()).stream()
                .map(st -> new TeacherStage(st.getStageNo(),st.getStageType(),tree(st.getContentJson()),tree(st.getKeyJson()))).toList();
    }
    /** Refs of a staged case are "{mediaId}:{page}" and point at the case's own training/ copy. */
    private ExamMediaService.Preview stagedMedia(TrainingCase c,Source source) {
        if(consentService!=null && !consentService.grantedScopes(c).contains(TrainingCaseConsentService.MEDIA))
            throw new BusinessException("该案例未获得影像使用授权");
        String id=source.ref().contains(":")?source.ref().substring(0,source.ref().indexOf(':')):source.ref();
        Media m=decode(Objects.toString(c.getMediaJson(),"[]"),new TypeReference<List<Media>>(){}).stream()
                .filter(x -> x.id().equals(id)).findFirst().orElseThrow(() -> new BusinessException("案例原图已不可用，请联系教师"));
        if(m.key().startsWith("training-quarantine/") || (c.getMediaReviewConfirmedAt()==null && !mediaReviewIssues(c).isEmpty()))
            throw new BusinessException(403,"教学媒体尚未通过人工复核");
        return media.preview(m.bucket(),m.key(),m.mime(),source.page());
    }
    private static int labTotal(ResultContent content) { return labTotal(content.labs()); }
    private static int labTotal(List<LabBlock> labs) {
        return labs==null?0:labs.stream().mapToInt(l -> l.metrics()==null?0:l.metrics().size()).sum();
    }
    private static String opt(String value,int max,String name) {
        if(value==null) return null;
        String v=value.strip();
        if(v.length()>max) throw new BusinessException(name+"最多"+max+"字");
        return v.isEmpty()?null:v;
    }
    private <T>T convert(JsonNode node,Class<T> type) {
        try { return json.treeToValue(node,type); } catch(Exception e) { throw new BusinessException("提交内容格式无效"); }
    }
    private JsonNode tree(String text) {
        try { return text==null?null:json.readTree(text); } catch(Exception e) { throw new IllegalStateException(e); }
    }

    // ---------- helpers ----------

    /** Quotes every cell and neutralizes spreadsheet formulas (=, +, -, @, tab, CR at the start). */
    static String csv(String value) {
        String text=value==null?"":value;
        if(!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0))>=0) text="'"+text;
        return "\""+text.replace("\"","\"\"")+"\"";
    }
    /** Codes are case-insensitive and ignore spaces/dashes; auth-service must normalize the same way. */
    public static String inviteHash(String code) {
        String normalized=Objects.toString(code,"").replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private String newCode() {
        StringBuilder b=new StringBuilder();
        for(int i=0;i<10;i++) { if(i==5) b.append('-'); b.append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]); }
        return b.toString();
    }
    static List<AnswerKey> validateKey(List<AnswerKey> key,int total,boolean complete) {
        Set<Integer> seen=new HashSet<>();
        List<AnswerKey> clean=new ArrayList<>();
        for(AnswerKey k:key) {
            if(k==null || k.findingIndex()<0 || k.findingIndex()>=total || !seen.add(k.findingIndex())) throw new BusinessException("答案键条目序号无效或重复");
            if(!Set.of("ACCEPT","REJECT").contains(Objects.toString(k.expected(),""))) throw new BusinessException("答案键须标明应采纳或应拒绝");
            List<String> reasons=k.keyReasons()==null?List.of():k.keyReasons().stream().distinct().toList();
            if(!REASONS.containsAll(reasons)) throw new BusinessException("答案键理由编码无效");
            if("REJECT".equals(k.expected()) && reasons.isEmpty()) throw new BusinessException("应拒绝的条目至少写一个关键理由");
            if(Objects.toString(k.note(),"").length()>500) throw new BusinessException("答案键说明最多500字");
            clean.add(new AnswerKey(k.findingIndex(),k.expected(),reasons,k.note()==null?null:k.note().strip()));
        }
        if(complete && seen.size()!=total) throw new BusinessException("发布前请为每条AI所见填写答案键");
        clean.sort(Comparator.comparingInt(AnswerKey::findingIndex));
        return clean;
    }
    private CaseDetail detail(TrainingCase c,TrainingAttempt a) {
        Quality q=decode(c.getAiQualityJson(),new TypeReference<Quality>(){});
        boolean done=a!=null && a.submitted();
        // Stage 3 material of a staged case stays hidden until the student reaches it.
        if(c.isStaged() && !done && (a==null || a.getCurrentStage()<StagedContracts.RESULT)) {
            return new CaseDetail(c.getId(),c.getCaseCode(),c.getTitle(),c.getProfile(),c.getCategory(),c.getProvenanceType(),null,null,
                    List.of(),List.of(),List.of(),List.of(),a==null?"NOT_STARTED":a.getStatus(),a==null?null:a.getStartedAt(),null,
                    List.of(),List.of(),null,null,null,null,c.getDifficulty(),null,null,trackOf(c),groupOf(c),c.getOrigin());
        }
        List<AnswerView> saved=a==null?List.of():answers.findByAttemptIdOrderByFindingIndexAsc(a.getId()).stream()
                .map(x -> new AnswerView(x.getFindingIndex(),x.getDecision(),reasons(x),x.getNote(),x.getAnsweredAt())).toList();
        return new CaseDetail(c.getId(),c.getCaseCode(),c.getTitle(),c.getProfile(),c.getCategory(),c.getProvenanceType(),null,null,
                studentSources(c),studentFindings(c),q.qualityIssues(),q.missingInformation(),a==null?"NOT_STARTED":a.getStatus(),
                a==null?null:a.getStartedAt(),a==null?null:a.getSubmittedAt(),saved,a==null?List.of():previewedRefs(a.getId()),
                done?teacherFindings(c):null,done?answerKey(c):null,done?c.getDisagreementNote():null,
                done?c.getTopic():null,c.getDifficulty(),done?rateFor(c,a):null,done?pointsOf(c,a):null,trackOf(c),groupOf(c),c.getOrigin());
    }
    private TeacherCase teacherView(TrainingCase c,long submitted) {
        TrainingCaseConsentRequest consent=consentService==null?null:consentService.latestEntity(c.getId());
        TrainingMedicalReview.AuthorView review = reviewFor(c);
        boolean reviewApproved = !"AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()) || review == null || "APPROVED".equals(review.status());
        return new TeacherCase(c.getId(),c.getCaseCode(),c.getTitle(),c.getProfile(),c.getCategory(),c.getScenarioId(),c.getStatus(),
                c.getSourceOrderId(),c.getSourceTaskId(),c.getSourceVersion(),c.getProvenance(),c.getDerivationNote(),c.getSortOrder(),
                sources(c),aiFindings(c),teacherFindings(c),answerKey(c),c.getDisagreementNote(),c.getPublishedAt(),submitted,
            c.getCaseType(),c.getProvenanceType(),c.getPrivacyConfirmedAt(),teacherStages(c),c.getPrivacyJson()!=null?privacyHits(c):List.of(),mediaReviewIssues(c),c.getMediaReviewConfirmedAt(),c.isCapturedVisit(),tree(c.getDeidentifyReportJson()),captureTimeline(c),
                c.getTopic(),c.getDifficulty(),c.getDifficultyNote(),c.getDifficultyAi(),
                c.getDifficultyAiReason()==null?List.of():decode(c.getDifficultyAiReason(),new TypeReference<List<String>>(){}),c.getDifficultyAiAt(),
                trackOf(c),c.getGroupCode(),c.getOrigin(),c.getContentRevision(),consent==null?null:consent.getStatus(),
                consent==null?null:consent.getExpiresAt(),consent==null?null:consent.getDecidedAt(),assignmentIds(c.getId()),
                reviewApproved, review==null?null:review.status(), review==null?null:review.note(), review==null?null:review.preferredReviewerName());
    }
    private List<CaptureEventView> captureTimeline(TrainingCase c) {
        if(c.getCaptureJobId()==null || captureEvents==null) return List.of();
        return captureEvents.findByJobIdOrderByIdAsc(c.getCaptureJobId()).stream()
                .map(e -> new CaptureEventView(e.getEventType(),e.getStatus(),e.getSourceCount(),e.getVersionHash(),e.getSummary(),e.getCreatedAt())).toList();
    }
    private InviteView inviteView(TrainingInvite i,String code) {
        return new InviteView(i.getId(),i.getLabel(),i.getMaxUses(),i.getUsedCount(),i.getExpiresAt(),Boolean.TRUE.equals(i.getEnabled()),i.getCreatedAt(),code,i.getCreatorType());
    }
    /** A student can only open a published case assigned to the student's registration session. */
    TrainingCase visible(DoctorAccount d, Long caseId, TrainingAttempt attempt) {
        if (consentService != null) consentService.expirePending();
        TrainingCase c=cases.findById(caseId).orElseThrow(() -> new BusinessException(404,"案例不存在"));
        boolean assigned=assignmentStore == null || (d != null && d.getTrainingInviteId() != null
                && assignmentStore.isAssigned(d.getTrainingInviteId(), c.getId()));
        boolean consented = consentService == null || consentService.studentVisible(c);
        if(assigned && ("PUBLISHED".equals(c.getStatus()) || ("RETIRED".equals(c.getStatus()) && attempt!=null && attempt.submitted()))
                && (consented || ("RETIRED".equals(c.getStatus()) && attempt!=null && attempt.submitted()))) return c;
        throw new BusinessException(404,"案例不存在或未发布");
    }

    /** Null means the service is running in a legacy isolated unit test; production uses an empty set for no invite. */
    private Set<Long> allowedCaseIds(DoctorAccount d) {
        if (assignmentStore == null) return null;
        if (d == null || d.getTrainingInviteId() == null) return Set.of();
        return assignmentStore.caseIdsForInvite(d.getTrainingInviteId());
    }

    /** Case scope for background report generation, which only has the student id available. */
    Set<Long> allowedCaseIdsForStudent(Long studentId) {
        if (assignmentStore == null) return null;
        if (studentId == null) return Set.of();
        TrainingStudents.Student student = students.all().get(studentId);
        if (student == null || student.inviteId() == null) return Set.of();
        return assignmentStore.caseIdsForInvite(student.inviteId());
    }

    private List<Long> assignmentIds(Long caseId) {
        return assignmentStore == null ? List.of() : List.copyOf(assignmentStore.inviteIdsForCase(caseId));
    }

    private void requireCaseAssignments(TrainingCase c) {
        if (assignmentStore != null && !assignmentStore.hasAnyForCase(c.getId()))
            throw new BusinessException("发布前至少分配一个实训场次");
    }
    private TrainingAttempt ensureAttemptForVisible(DoctorAccount d,Long caseId) {
        TrainingAttempt existing=tx.execute(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
            visible(d,caseId,a); return a;
        });
        return existing!=null?existing:ensureAttempt(caseId,d.getId());
    }
    /** Idempotent. A concurrent insert loses on the unique key and re-reads the winner. */
    private TrainingAttempt ensureAttempt(Long caseId,Long studentId) {
        try {
            return tx.execute(s -> attempts.findByCaseIdAndStudentId(caseId,studentId)
                    .orElseGet(() -> attempts.saveAndFlush(new TrainingAttempt(caseId,studentId))));
        } catch(DataIntegrityViolationException e) {
            return tx.execute(s -> attempts.findByCaseIdAndStudentId(caseId,studentId).orElseThrow(() -> e));
        }
    }
    private List<String> previewedRefs(Long attemptId) {
        return events.findByAttemptIdAndEventType(attemptId,PREVIEWED).stream().map(this::ref).filter(Objects::nonNull).distinct().toList();
    }
    private String ref(TrainingEvent e) {
        if(e.getPayloadJson()==null) return null;
        Object r=decode(e.getPayloadJson(),new TypeReference<Map<String,Object>>(){}).get("ref");
        return r==null?null:r.toString();
    }
    void requireStudent(DoctorAccount d) {
        if(d==null || !Boolean.TRUE.equals(d.getEnabled()) || !"student".equals(d.getRoleId())) throw new BusinessException(403,"需要学生账号");
    }
    /** Outpatient, exam and lab doctors may all author cases; a staged case combines their three views. */
    private void requireTeacher(DoctorAccount d) {
        if(d==null || !Boolean.TRUE.equals(d.getEnabled()) || !TEACHER_ROLES.contains(d.getRoleId())) throw new BusinessException(403,"需要临床医生（教师）权限");
    }
    private void requireOutpatientTeacher(DoctorAccount d) {
        if(d==null || !Boolean.TRUE.equals(d.getEnabled()) || !"doctor".equals(d.getRoleId())) throw new BusinessException(403,"只有门诊医生可以从真实就诊创建实训");
        if(d.getLinkedDoctor()==null || d.getLinkedDoctor().getId()==null) throw new BusinessException(403,"当前门诊医生未关联执业医生档案");
    }
    private static String required(String value,int max,String name) {
        String v=Objects.toString(value,"").strip();
        if(v.isEmpty() || v.length()>max) throw new BusinessException(name+"必填，最多"+max+"字");
        return v;
    }
    private static boolean hasCaseEdits(UpdateCase input) {
        return input.title()!=null || input.category()!=null || input.scenarioId()!=null || input.provenance()!=null
                || input.derivationNote()!=null || input.sortOrder()!=null || input.answerKey()!=null
                || input.disagreementNote()!=null || input.provenanceType()!=null || input.privacyConfirmed()!=null
                || input.topic()!=null || input.difficulty()!=null || input.difficultyNote()!=null
                || input.group()!=null || input.origin()!=null;
    }
    private static String optional(String value,int max,String name) {
        if(value==null) return null;
        return limit(value.strip(),max,name);
    }
    private static String limit(String value,int max,String name) {
        if(value.length()>max) throw new BusinessException(name+"最多"+max+"字");
        return value;
    }
    private static LocalDateTime expiry(String text) {
        LocalDateTime t=parseTime(text);
        if(t==null) throw new BusinessException("请填写有效期");
        if(!t.isAfter(LocalDateTime.now())) throw new BusinessException("有效期必须晚于当前时间");
        return t;
    }
    private static LocalDateTime clientTime(String text) { return parseTime(text); }
    private static LocalDateTime parseTime(String text) {
        if(text==null || text.isBlank()) return null;
        try { return OffsetDateTime.parse(text).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(); } catch(Exception ignored) {}
        try { return LocalDateTime.parse(text); } catch(Exception ignored) {}
        return null;
    }
    List<Source> sources(TrainingCase c) { return decode(c.getSourcesJson(),new TypeReference<List<Source>>(){}); }
    private List<Source> studentSources(TrainingCase c) {
        if(consentService!=null && !consentService.grantedScopes(c).contains(TrainingCaseConsentService.MEDIA)) return List.of();
        return sources(c);
    }
    private List<Finding> studentFindings(TrainingCase c) {
        List<Finding> findings=aiFindings(c);
        if(consentService != null) {
            Set<String> scopes = consentService.grantedScopes(c);
            if (!scopes.contains(TrainingCaseConsentService.AI_PROCESSING)) return List.of();
            if (!scopes.contains(TrainingCaseConsentService.MEDIA)) {
                // Measurements, lesion coordinates and source references are derived from media.
                return findings.stream().map(f -> new Finding(f.structure(),f.status(),f.description(),"",f.origin(),List.of(),f.limitation(),null)).toList();
            }
            return findings;
        }
        // Lesion coordinates are derived from the image as well; omit them together with source refs
        // when the patient did not grant the MEDIA scope.
        return findings;
    }
    List<Finding> aiFindings(TrainingCase c) { return decode(c.getAiFindingsJson(),new TypeReference<List<Finding>>(){}); }
    private List<Finding> teacherFindings(TrainingCase c) { return decode(c.getTeacherFindingsJson(),new TypeReference<List<Finding>>(){}); }
    List<AnswerKey> answerKey(TrainingCase c) { return decode(c.getAnswerKeyJson(),new TypeReference<List<AnswerKey>>(){}); }
    List<String> reasons(TrainingAnswer x) { return decode(x.getReasonsJson(),new TypeReference<List<String>>(){}); }
    /** Keep the pessimistic lock in production while remaining compatible with lightweight repository fakes. */
    private TrainingCase lockCase(Long id) {
        return cases.lock(id).orElseGet(() -> cases.findById(id).orElseThrow(() -> new BusinessException(404,"案例不存在")));
    }
    String encode(Object o){try{return json.writeValueAsString(o);}catch(Exception e){throw new IllegalStateException(e);}}
    <T>T decode(String text,TypeReference<T> type){try{return json.readValue(text,type);}catch(Exception e){throw new IllegalStateException(e);}}
}
