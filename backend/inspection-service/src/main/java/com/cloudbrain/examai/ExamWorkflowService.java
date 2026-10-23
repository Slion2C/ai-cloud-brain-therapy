package com.cloudbrain.examai;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.ExamProfile;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.training.StagedContracts;
import com.cloudbrain.training.TrainingPrivacy;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Order locking serializes attachment changes, review revisions and final adoption. No model call holds a DB lock. */
@Service
public class ExamWorkflowService {
    public record Start(List<Selection> selections, String scope, String clinicalContext) {}
    public record Review(int version, List<Finding> findings) {}
    public record AnalysisData(List<Source> sources, AnalysisResult analysis) {}
    public record TaskView(Long id, Long orderId, String kind, String profile, String status, Long parentId,
            int confirmedVersion, List<Selection> selections, String scope, String clinicalContext,
            Object result, List<Finding> confirmedFindings, String error, String sourceType, Progress progress) {}
    /** Live status of a running task. Counts only; partial model output is never exposed. */
    public record Progress(String phase, int receivedTokens, int batchesDone, int batchesTotal, long elapsedSeconds) {}
    /** Up to this many image batches of one task are sent to the model concurrently. */
    static final int BATCH_PARALLELISM = 3;
    private final ExamAiTaskRepository tasks;
    private final ExamOrderRepository orders;
    private final ExamAttachmentRepository attachments;
    private final ExamMediaService media;
    private final AttachmentStorageService storage;
    private final AiInternalClient ai;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<com.cloudbrain.examlesion.ExamLesionWorkflow> lesionWorkflow;
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), r -> { Thread t=new Thread(r,"exam-ai"); t.setDaemon(true); return t; }, new ThreadPoolExecutor.AbortPolicy());
    // Shared by the two task workers: at most 2 x BATCH_PARALLELISM upstream calls, which keeps provider 429s rare.
    private final ExecutorService batches = Executors.newFixedThreadPool(2*BATCH_PARALLELISM,
            r -> { Thread t=new Thread(r,"exam-ai-batch"); t.setDaemon(true); return t; });
    /** In memory only: one inspection instance runs tasks, and recover() fails RUNNING tasks after a restart anyway. */
    private final Map<Long,LiveProgress> live = new ConcurrentHashMap<>();
    static final class LiveProgress {
        final long startedAt=System.nanoTime();
        volatile String phase="准备资料";
        volatile int batchesDone, batchesTotal;
        final Map<Integer,Integer> tokens=new ConcurrentHashMap<>();
        Progress view(){ return new Progress(phase,tokens.values().stream().mapToInt(Integer::intValue).sum(),batchesDone,batchesTotal,
                TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-startedAt)); }
    }
    public ExamWorkflowService(ExamAiTaskRepository tasks, ExamOrderRepository orders, ExamAttachmentRepository attachments,
            ExamMediaService media, AttachmentStorageService storage, AiInternalClient ai, ObjectMapper json, PlatformTransactionManager tm) {
        this.tasks=tasks; this.orders=orders; this.attachments=attachments; this.media=media; this.storage=storage;
        this.ai=ai; this.json=json; this.tx=new TransactionTemplate(tm);
    }
    @PreDestroy void stop(){ workers.shutdownNow(); batches.shutdownNow(); }
    @EventListener(ApplicationReadyEvent.class) public void recover() {
        tx.executeWithoutResult(s -> tasks.findByStatusIn(List.of("PENDING","RUNNING")).forEach(t -> t.fail("服务重启中断了任务，请重新发起；可继续手工录入")));
    }
    public TaskView analyze(DoctorAccount doctor, Long orderId, Start input) {
        authorize(doctor);
        Long id=tx.execute(s -> {
            ExamOrder order=editable(orderId);
            String profile=profile(order);
            validateSelections(input);
            String prefix=Objects.toString(order.getClinicalDiagnosis(),"")+"；"+Objects.toString(order.getPurpose(),"")+"；";
            String supplied=Objects.toString(input.clinicalContext(),"");
            String context=supplied.startsWith(prefix)?supplied:prefix+supplied;
            String hash=hash(orderId,input.selections());
            stale(orderId);
            return tasks.saveAndFlush(new ExamAiTask(orderId,doctor.getId(),"ANALYSIS",profile,null,0,hash,
                    encode(input.selections()),resolvedScope(profile,input),context)).getId();
        });
        dispatch(id);
        return get(doctor,orderId,id);
    }
    public TaskView confirm(DoctorAccount doctor,Long orderId,Long id,Review review) {
        authorize(doctor);
        return tx.execute(s -> {
            editable(orderId); ExamAiTask task=task(orderId,id); requireKind(task,"ANALYSIS"); validSources(task);
            if(task.getSourceHash().startsWith("DICOM-")) throw new BusinessException("DICOM所见请在病灶工作区核对，避免绕过ROI版本校验");
            if(!"SUCCEEDED".equals(task.getStatus()) || review==null || review.version()!=task.getConfirmedVersion())
                throw new BusinessException("所见版本已变更或分析未成功，请刷新后核对");
            AnalysisData data=decode(task.getResultJson(),AnalysisData.class);
            validateReview(review.findings(),data.sources(),task.getProfile());
            tasks.findByParentId(id).forEach(t -> t.state("STALE"));
            task.confirm(encode(review.findings()),doctor.getId());
            List<Object> history=new ArrayList<>(Arrays.asList(decode(task.getReviewHistoryJson(),Object[].class)));
            history.add(Map.of("version",task.getConfirmedVersion(),"doctorId",doctor.getId(),"confirmedAt",java.time.LocalDateTime.now().toString(),"findings",review.findings()));
            task.reviewHistory(encode(history));
            return view(task);
        });
    }
    public TaskView report(DoctorAccount doctor,Long orderId,Long analysisId,int version) {
        authorize(doctor);
        Long id=tx.execute(s -> {
            editable(orderId); ExamAiTask parent=task(orderId,analysisId); requireKind(parent,"ANALYSIS"); validSources(parent);
            if(!"SUCCEEDED".equals(parent.getStatus()) || parent.getConfirmedJson()==null || version<1 || parent.getConfirmedVersion()!=version)
                throw new BusinessException("请先确认当前版本的所见");
            tasks.findByParentId(analysisId).forEach(t -> t.state("STALE"));
            return tasks.saveAndFlush(new ExamAiTask(orderId,doctor.getId(),"REPORT",parent.getProfile(),analysisId,version,
                    parent.getSourceHash(),parent.getSelectionsJson(),parent.getScopeText(),parent.getClinicalContext())).getId();
        });
        dispatch(id); return get(doctor,orderId,id);
    }
    public TaskView editReview(DoctorAccount doctor,Long orderId,Long id) {
        authorize(doctor);
        return tx.execute(s -> { editable(orderId); ExamAiTask t=task(orderId,id); requireKind(t,"ANALYSIS");
            if(t.getSourceHash().startsWith("DICOM-")) throw new BusinessException("DICOM所见请在病灶工作区修改");
            t.unconfirm(); tasks.findByParentId(id).forEach(child -> child.state("STALE")); return view(t); });
    }

    /** Registers already confirmed ROI findings as the report workflow parent. */
    public Long registerLesionAnalysis(DoctorAccount doctor,Long orderId,List<Finding> findings,String scope,List<String> limits,String hash) {
        authorize(doctor);
        ExamOrder order=editable(orderId);
        ExamAiTask analysis=new ExamAiTask(orderId,doctor.getId(),"ANALYSIS","CHEST_CT",null,0,hash,"[]",scope,
            Objects.toString(order.getClinicalDiagnosis(),"")+"；"+Objects.toString(order.getPurpose(),""));
        analysis.succeed(encode(new AnalysisData(List.of(),new AnalysisResult(findings,limits,List.of()))));
        analysis.confirm(encode(findings),doctor.getId());
        return tasks.saveAndFlush(analysis).getId();
    }
    public TaskView adopt(DoctorAccount doctor,Long orderId,Long id) {
        authorize(doctor);
        return tx.execute(s -> { editable(orderId); ExamAiTask t=task(orderId,id); validReport(t);
            t.adopt(doctor.getId()); return view(t); });
    }
    public void invalidate(DoctorAccount doctor,Long orderId) {
        authorize(doctor); tx.executeWithoutResult(s -> { editable(orderId); stale(orderId); });
    }
    public List<TaskView> list(DoctorAccount doctor,Long orderId) {
        authorize(doctor);
        return tx.execute(s -> { requireOrder(orderId); refresh(orderId); return tasks.findByOrderIdOrderByIdDesc(orderId).stream().map(this::view).toList(); });
    }
    public TaskView get(DoctorAccount doctor,Long orderId,Long id) {
        authorize(doctor); return tx.execute(s -> { requireOrder(orderId); refresh(orderId); return view(task(orderId,id)); });
    }
    /** Confirmed analysis copied into a training case. The case keeps its own copy, so later order edits do not change it. */
    public record TrainingSnapshot(Long orderId, Long taskId, int version, String profile, List<Source> sources,
            List<Finding> aiFindings, List<String> qualityIssues, List<String> missingInformation, List<Finding> confirmedFindings,
            StagedContracts.Privacy privacy, Long patientId, Long registrationId) {
        public TrainingSnapshot(Long orderId, Long taskId, int version, String profile, List<Source> sources,
                List<Finding> aiFindings, List<String> qualityIssues, List<String> missingInformation, List<Finding> confirmedFindings) {
            this(orderId,taskId,version,profile,sources,aiFindings,qualityIssues,missingInformation,confirmedFindings,null,null,null);
        }
        public TrainingSnapshot(Long orderId, Long taskId, int version, String profile, List<Source> sources,
                List<Finding> aiFindings, List<String> qualityIssues, List<String> missingInformation, List<Finding> confirmedFindings,
                StagedContracts.Privacy privacy) {
            this(orderId,taskId,version,profile,sources,aiFindings,qualityIssues,missingInformation,confirmedFindings,privacy,null,null);
        }
    }
    public TrainingSnapshot trainingSnapshot(DoctorAccount doctor,Long orderId,Long id) {
        authorize(doctor);
        return tx.execute(s -> {
            requireOrder(orderId); ExamAiTask t=task(orderId,id); requireKind(t,"ANALYSIS");
            if(t.getSourceHash().startsWith("DICOM-")) throw new BusinessException("DICOM病灶任务暂不支持发布为实训案例");
            if(!"SUCCEEDED".equals(t.getStatus()) || t.getConfirmedJson()==null) throw new BusinessException("请先确认当前版本的所见，再发布为实训案例");
            validSources(t);
            AnalysisData data=decode(t.getResultJson(),AnalysisData.class);
            AnalysisResult a=data.analysis();
            ExamOrder order=orders.findById(orderId).orElseThrow(() -> new BusinessException(404,"检查单不存在"));
            return new TrainingSnapshot(orderId,id,t.getConfirmedVersion(),t.getProfile(),data.sources(),a.findings(),
                    a.qualityIssues(),a.missingInformation(),findings(t),privacy(order),order.getPatient().getId(),
                    order.getRegistration()==null?null:order.getRegistration().getId());
        });
    }
    /**
     * Latest confirmed, still-valid image analysis of an order, for staged training cases. The caller checks the
     * teacher role; returns null when the order has no usable confirmed analysis.
     */
    public TrainingSnapshot latestConfirmedSnapshot(Long orderId) {
        return tx.execute(s -> {
            for(ExamAiTask t:tasks.findByOrderIdOrderByIdDesc(orderId)) {
                if(!"ANALYSIS".equals(t.getKind()) || t.getSourceHash().startsWith("DICOM-")) continue;
                if(!"SUCCEEDED".equals(t.getStatus()) || t.getConfirmedJson()==null) continue;
                try { validSources(t); } catch(BusinessException e) { continue; }
                AnalysisData data=decode(t.getResultJson(),AnalysisData.class);
                AnalysisResult a=data.analysis();
                ExamOrder order=orders.findById(orderId).orElse(null);
                if(order==null || order.getPatient()==null || order.getRegistration()==null) continue;
                return new TrainingSnapshot(orderId,t.getId(),t.getConfirmedVersion(),t.getProfile(),data.sources(),a.findings(),
                        a.qualityIssues(),a.missingInformation(),findings(t),privacy(order),order.getPatient().getId(),
                        order.getRegistration().getId());
            }
            return null;
        });
    }
    private StagedContracts.Privacy privacy(ExamOrder order) {
        return TrainingPrivacy.tokens(order.getPatient().getName(),order.getPatient().getPhone(),order.getPatient().getUsername(),
                order.getRegistration().getRegistrationNo());
    }
    public ExamMediaService.Preview preview(DoctorAccount doctor,Long orderId,Long attachmentId,int page) {
        authorize(doctor); return tx.execute(s -> { requireOrder(orderId); return media.preview(attachment(orderId,attachmentId),page); });
    }
    /** Called in the completion transaction, which holds the same order lock. The client never supplies AI text. */
    public String acceptedText(Long orderId, Long draftId, String legacyText) {
        if(legacyText!=null && !legacyText.isBlank()) throw new BusinessException("旧版AI文本不可提交，请在新工作区确认并采用报告草稿");
        if(draftId==null) return null;
        ExamAiTask draft=task(orderId,draftId);
        validReport(draft);
        if(!"ADOPTED".equals(draft.getStatus())) throw new BusinessException("报告草稿尚未由医生采用");
        ReportResult r=decode(draft.getResultJson(),ReportResult.class);
        return "所见\n"+r.findings()+"\n提示\n"+r.impression()+"\n建议\n"+r.recommendations()+"\n局限性\n"+r.limitations();
    }
    private void dispatch(Long id) {
        try { workers.execute(() -> run(id)); }
        catch(RejectedExecutionException e) { tx.executeWithoutResult(s -> tasks.findById(id).orElseThrow().fail("分析队列已满，请稍后重试")); }
    }
    private void run(Long id) {
        long jobStarted=System.nanoTime();
        try {
            ExamAiTask snapshot=tx.execute(s -> {
                editable(tasks.orderId(id)); ExamAiTask seed=tasks.findById(id).orElseThrow();
                if(!"PENDING".equals(seed.getStatus())) return null;
                validSources(seed); seed.state("RUNNING"); return seed;
            });
            if(snapshot==null) return;
            Object result;
            if("ANALYSIS".equals(snapshot.getKind())) {
                LiveProgress progress=new LiveProgress(); live.put(id,progress);
                List<ImageInput> images=new ArrayList<>();
                for(Selection selection:selections(snapshot)) {
                    ExamAttachment a=tx.execute(s -> attachment(snapshot.getOrderId(),selection.attachmentId()));
                    images.addAll(media.prepare(a,selection,24-images.size()));
                    if(images.stream().mapToLong(i -> i.dataUrl().length()).sum()>96L*1024*1024)
                        throw new BusinessException("所选图像编码后超过96MB，请缩小分析范围或无损优化图片");
                }
                List<AnalysisResult> results=analyzeBatches(snapshot,images,progress);
                List<Finding> findings=new ArrayList<>(); List<String> quality=new ArrayList<>(); List<String> missing=new ArrayList<>();
                for(AnalysisResult batch:results) {
                    findings.addAll(batch.findings()); quality.addAll(batch.qualityIssues()); missing.addAll(batch.missingInformation());
                }
                progress.phase="校验并保存所见";
                quality.add("仅分析所选图片／页面；附件数量不能证明检查完整。已有报告仅作为引用文字。");
                result=new AnalysisData(images.stream().map(ImageInput::source).toList(),new AnalysisResult(findings,quality.stream().distinct().toList(),missing.stream().distinct().toList(),mergeEvidence(results, findings)));
            } else {
                ReportRequest request=tx.execute(s -> {
                    editable(snapshot.getOrderId()); ExamAiTask p=task(snapshot.getOrderId(),snapshot.getParentId());
                    validParent(snapshot,p);
                    AnalysisData data=decode(p.getResultJson(),AnalysisData.class);
                    List<String> limits=new ArrayList<>(data.analysis().qualityIssues()); limits.addAll(data.analysis().missingInformation()); limits.add("资料范围："+p.getScopeText());
                    return new ReportRequest(p.getProfile(),p.getClinicalContext(),p.getScopeText(),findings(p),limits);
                });
                if(snapshot.getSourceHash().startsWith("DICOM-")) {
                    var input=tx.execute(s -> lesionWorkflow.getObject().reportInput(snapshot.getOrderId(),snapshot.getParentId(),request));
                    ReportResult base=ai.generateExamReport(request);
                    List<Citation> cited=new ArrayList<>(base.citations());List<String> comparisonTexts=new ArrayList<>();
                    for(var comparison:input.comparisons()) {
                        if(System.nanoTime()-jobStarted>java.util.concurrent.TimeUnit.MINUTES.toNanos(30))throw new BusinessException("病灶报告生成超过30分钟，已确认资料保留，请减少单次比较范围或手工处理");
                        if(comparison.cases().isEmpty())continue;
                        boolean active=tx.execute(s -> "RUNNING".equals(task(snapshot.getOrderId(),id).getStatus()));
                        if(!active)return;
                        var compared=ai.organizeLesion(ai.compareLesion(comparison));
                        comparisonTexts.add(compared.text());
                        for(Citation c:compared.citations())if(cited.stream().noneMatch(old->Objects.equals(c.evidenceId(),old.evidenceId())))cited.add(c);
                    }
                    result=new ReportResult(base.findings(),base.impression()+(comparisonTexts.isEmpty()?"":"\n\n"+String.join("\n",comparisonTexts)),
                        base.recommendations(),base.limitations()+"；病例相似性不是确诊；候选框尺寸不是临床长径。",cited,base.ragStatus(),base.evidenceSummary());
                } else result=ai.generateExamReport(request);
            }
            tx.executeWithoutResult(s -> {
                editable(snapshot.getOrderId()); ExamAiTask live=task(snapshot.getOrderId(),id);
                if(!"RUNNING".equals(live.getStatus())) return;
                validSources(live);
                if("REPORT".equals(live.getKind())) validParent(live,task(live.getOrderId(),live.getParentId()));
                live.succeed(encode(result));
            });
        } catch(Exception e) {
            tx.executeWithoutResult(s -> { requireOrder(tasks.orderId(id)); ExamAiTask t=tasks.findById(id).orElseThrow();
                if(Set.of("PENDING","RUNNING").contains(t.getStatus())) t.fail(e instanceof BusinessException ? e.getMessage() : "AI或存储服务调用失败，请检查服务配置并重试；可继续手工录入"); });
        } finally {
            live.remove(id);
        }
    }

    private AiEvidenceSummary mergeEvidence(List<AnalysisResult> results, List<Finding> findings) {
        List<AiEvidenceSummary> summaries = results.stream().map(AnalysisResult::evidenceSummary)
                .filter(Objects::nonNull).toList();
        if (summaries.isEmpty()) return null;
        String gate = summaries.stream().anyMatch(s -> AiEvidenceSummary.BLOCKED.equals(s.gate()))
                ? AiEvidenceSummary.BLOCKED
                : summaries.stream().anyMatch(s -> AiEvidenceSummary.REVIEW_REQUIRED.equals(s.gate()))
                ? AiEvidenceSummary.REVIEW_REQUIRED : AiEvidenceSummary.READY_FOR_REVIEW;
        int claims = findings == null ? 0 : findings.size();
        int supported = summaries.stream().map(AiEvidenceSummary::supportedClaimCount).filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
        int sources = summaries.stream().mapToInt(AiEvidenceSummary::validSourceCount).sum();
        List<String> reasons = summaries.stream().flatMap(s -> s.reasonCodes().stream()).distinct().toList();
        // Each summary stores one edge per source. Keep those edges for the
        // doctor panel, but count logical claims by claimId and re-key the
        // independent image batches so equal local indexes cannot collapse.
        List<com.cloudbrain.common.ai.AiEvidenceClaim> claimEdges = new ArrayList<>();
        int summaryIndex = 0;
        for (AiEvidenceSummary summary : summaries) {
            summaryIndex++;
            for (var claim : summary.claims()) {
                String claimId = claim.claimId() == null ? null
                        : com.cloudbrain.common.ai.AiEvidenceClaim.opaqueReference("exam-batch-claim", summaryIndex + ":" + claim.claimId());
                claimEdges.add(new com.cloudbrain.common.ai.AiEvidenceClaim(claimId, claim.claimType(), claim.claimText(),
                        claim.sourceId(), claim.sourceVersion(), claim.reviewStatus(), claim.patientScope(), claim.orderScope(),
                        claim.observedAt(), claim.unit(), claim.supportStatus(), claim.conflictType()));
            }
        }
        long emittedClaims = claimEdges.stream().map(com.cloudbrain.common.ai.AiEvidenceClaim::claimId)
                .filter(Objects::nonNull).distinct().count();
        int emittedClaimCount = claimEdges.isEmpty() ? claims : Math.toIntExact(emittedClaims);
        int emittedSupported = Math.min(emittedClaimCount, Math.max(0, supported));
        return new AiEvidenceSummary(gate, "VISION", emittedClaimCount, emittedSupported, sources,
                summaries.stream().anyMatch(AiEvidenceSummary::conflict), reasons, UUID.randomUUID().toString(), claimEdges);
    }
    /** Runs 6-image batches concurrently, returns them in image order, and fails the whole task if any batch fails. */
    List<AnalysisResult> analyzeBatches(ExamAiTask snapshot,List<ImageInput> images,LiveProgress progress) throws InterruptedException {
        int total=(images.size()+5)/6;
        progress.batchesTotal=total; progress.phase=total>1?"识别中（"+total+" 批并行）":"识别中";
        Semaphore permits=new Semaphore(BATCH_PARALLELISM);
        List<Future<AnalysisResult>> futures=new ArrayList<>();
        for(int b=0;b<total;b++) {
            int batch=b; List<ImageInput> part=images.subList(b*6,Math.min(b*6+6,images.size()));
            futures.add(batches.submit(() -> {
                permits.acquire();
                try {
                    AnalysisResult r=ai.analyzeExam(new AnalysisRequest(snapshot.getProfile(),snapshot.getClinicalContext(),snapshot.getScopeText(),part),
                            tokens -> progress.tokens.put(batch,tokens));
                    synchronized(progress) { progress.batchesDone++; }
                    return r;
                } finally { permits.release(); }
            }));
        }
        List<AnalysisResult> results=new ArrayList<>();
        try {
            for(Future<AnalysisResult> f:futures) results.add(f.get());
        } catch(ExecutionException e) {
            futures.forEach(f -> f.cancel(true));
            if(e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch(InterruptedException e) {
            futures.forEach(f -> f.cancel(true)); throw e;
        }
        return results;
    }
    private void validReport(ExamAiTask t) {
        requireKind(t,"REPORT");
        if(!Set.of("SUCCEEDED","ADOPTED").contains(t.getStatus())) throw new BusinessException("草稿未成功或已过期，请重新生成");
        validSources(t); validParent(t,task(t.getOrderId(),t.getParentId()));
    }
    private void validParent(ExamAiTask t,ExamAiTask p) {
        if(!"SUCCEEDED".equals(p.getStatus()) || p.getConfirmedJson()==null || t.getConfirmedVersion()!=p.getConfirmedVersion())
            throw new BusinessException("确认所见已变更，草稿失效");
    }
    private void refresh(Long orderId) {
        for(ExamAiTask t:tasks.findByOrderIdOrderByIdDesc(orderId)) {
            if(Set.of("FAILED","STALE").contains(t.getStatus())) continue;
            try { validSources(t); } catch(BusinessException e) { t.state("STALE"); }
        }
    }
    private void validSources(ExamAiTask t) {
        if(t.getSourceHash().startsWith("DICOM-")) {
            lesionWorkflow.getObject().validateAnalysis(t.getOrderId(),"ANALYSIS".equals(t.getKind())?t.getId():t.getParentId());
            return;
        }
        if(!t.getSourceHash().equals(hash(t.getOrderId(),selections(t)))) throw new BusinessException("附件已变更，需重新识别并确认");
    }
    private String hash(Long orderId,List<Selection> selections) {
        StringBuilder value=new StringBuilder(encode(selections));
        for(Selection sel:selections) {
            ExamAttachment a=attachment(orderId,sel.attachmentId());
            value.append('|').append(a.getObjectKey()).append('|').append(a.getConfirmedAt()).append('|')
                    .append(storage.objectFingerprint(a.getBucketName(),a.getObjectKey()));
        }
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private ExamAttachment attachment(Long orderId,Long id) {
        ExamAttachment a=attachments.findById(id).orElseThrow(() -> new BusinessException("附件不存在"));
        if(!orderId.equals(a.getOrderId()) || !a.isReady()) throw new BusinessException("附件不属于本次检查或不可用");
        return a;
    }
    private ExamOrder requireOrder(Long id) { return orders.lock(id).orElseThrow(() -> new BusinessException("检查订单不存在")); }
    private ExamOrder editable(Long id) { ExamOrder o=requireOrder(id); if(!"PROCESSING".equals(o.getStatus())) throw new BusinessException("请在检查进行中处理资料"); return o; }
    private String profile(ExamOrder o) {
        try { return ExamProfile.valueOf(o.getExamItem().getExamProfileCode()).name(); }
        catch(Exception e) { throw new BusinessException("此检查尚未配置四项检查类型，请手工填写"); }
    }
    private ExamAiTask task(Long orderId,Long id) {
        ExamAiTask t=tasks.findById(id).orElseThrow(() -> new BusinessException("任务不存在"));
        if(!orderId.equals(t.getOrderId())) throw new BusinessException(403,"任务不属于当前订单"); return t;
    }
    private void stale(Long orderId) { tasks.findByOrderIdOrderByIdDesc(orderId).forEach(t -> { if(!"FAILED".equals(t.getStatus())) t.state("STALE"); }); }
    private void requireKind(ExamAiTask t,String kind) { if(!kind.equals(t.getKind())) throw new BusinessException("任务类型不匹配"); }
    private void authorize(DoctorAccount d) { if(d==null || !Boolean.TRUE.equals(d.getEnabled()) || !"exam".equals(d.getRoleId())) throw new BusinessException(403,"需要检查医生权限"); }
    static String resolvedScope(String profile, Start input) {
        // Preserve factual scope from legacy clients; new UI derives scope from selected attachments.
        return input.scope()==null || input.scope().isBlank()
                ? ExamProfile.valueOf(profile).selectedScope(input.selections().size()) : input.scope().strip();
    }
    static void validateSelections(Start input) {
        if(input==null || input.selections()==null || input.selections().isEmpty() || input.selections().size()>24
                || Objects.toString(input.scope(),"").length()>2000 || Objects.toString(input.clinicalContext(),"").length()>4000)
            throw new BusinessException("请选择1–24个附件；资料范围最多2000字，补充临床信息最多4000字");
        Set<Long> ids=new HashSet<>();
        for(Selection s:input.selections()) {
            if(s==null || s.attachmentId()==null || !ids.add(s.attachmentId()) || !Set.of("ORIGINAL_IMAGE","EXISTING_REPORT").contains(Objects.toString(s.purpose(),""))
                    || Objects.toString(s.view(),"").length()>100 || Objects.toString(s.organ(),"").length()>100)
                throw new BusinessException("附件重复或用途、窗位、器官标记无效");
            if(s.pages()!=null && (s.pages().size()>24 || new HashSet<>(s.pages()).size()!=s.pages().size() || s.pages().stream().anyMatch(p -> p==null || p<1)))
                throw new BusinessException("页码必须为不重复的正整数，单次最多24页");
        }
    }
    static void validateReview(List<Finding> findings,List<Source> sources) {
        validateReview(findings, sources, null);
    }
    static void validateReview(List<Finding> findings,List<Source> sources,String profile) {
        if(findings==null || findings.isEmpty() || findings.size()>240) throw new BusinessException("请填写1–240条确认所见");
        Map<String,Source> refs=new HashMap<>(); sources.forEach(s -> refs.put(s.ref(),s));
        for(Finding f:findings) {
            if(f==null || f.structure()==null || f.structure().isBlank() || f.description()==null || f.description().isBlank()
                    || f.description().length()>4000 || Objects.toString(f.measurement(),"").length()>500 || Objects.toString(f.limitation(),"").length()>2000
                    || !Set.of("ABNORMAL","NORMAL_VISIBLE","NOT_EVALUABLE").contains(Objects.toString(f.status(),""))
                    || !Set.of("MODEL_OBSERVATION","EXISTING_REPORT","DEVICE_TEXT","DOCTOR").contains(Objects.toString(f.origin(),""))
                    || f.sourceRefs()==null || !refs.keySet().containsAll(f.sourceRefs()) || (!"DOCTOR".equals(f.origin()) && f.sourceRefs().isEmpty()))
                throw new BusinessException("所见字段或附件来源不合法");
            if(!"DOCTOR".equals(f.origin()) && f.sourceRefs().stream().anyMatch(r -> "EXISTING_REPORT".equals(refs.get(r).purpose())) && !"EXISTING_REPORT".equals(f.origin()))
                throw new BusinessException("已有报告必须标记为报告文字引用");
            validateLesion3d(f.lesion3d(), profile);
        }
    }
    private static void validateLesion3d(Lesion3d lesion, String profile) {
        if (lesion == null) return;
        if (profile != null && !"CHEST_CT".equals(profile))
            throw new BusinessException("三维病灶定位首版仅支持胸部 CT");
        Coordinates c = lesion.coordinates();
        if (blank(lesion.lesionId()) || blank(lesion.organ()) || blank(lesion.side())
                || blank(lesion.positionLabel()) || c == null
                || !validCoordinate(c.x()) || !validCoordinate(c.y()) || !validCoordinate(c.z())
                || !"DOCTOR_CONFIRMED".equals(lesion.source()) || !"CONFIRMED".equals(lesion.status())
                || Objects.toString(lesion.measurementText(), "").length() > 500
                || Objects.toString(lesion.doctorNote(), "").length() > 2000)
            throw new BusinessException("三维病灶定位字段无效");
    }
    private static boolean validCoordinate(Double value) {
        return value != null && Double.isFinite(value) && value >= -1d && value <= 1d;
    }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private TaskView view(ExamAiTask t) { return new TaskView(t.getId(),t.getOrderId(),t.getKind(),t.getProfile(),t.getStatus(),t.getParentId(),t.getConfirmedVersion(),selections(t),t.getScopeText(),t.getClinicalContext(),
            t.getResultJson()==null?null:decode(t.getResultJson(),Object.class), t.getConfirmedJson()==null?List.of():findings(t),t.getErrorMessage(),t.getSourceHash().startsWith("DICOM-")?"DICOM":"ATTACHMENTS",
            "RUNNING".equals(t.getStatus()) && live.containsKey(t.getId()) ? live.get(t.getId()).view() : null); }
    private List<Selection> selections(ExamAiTask t){ try { return json.readValue(t.getSelectionsJson(),new TypeReference<List<Selection>>(){}); } catch(Exception e){throw new IllegalStateException(e);} }
    private List<Finding> findings(ExamAiTask t){ try { return json.readValue(t.getConfirmedJson(),new TypeReference<List<Finding>>(){}); } catch(Exception e){throw new IllegalStateException(e);} }
    private String encode(Object o){try{return json.writeValueAsString(o);}catch(Exception e){throw new IllegalStateException(e);}}
    private <T>T decode(String text,Class<T> type){try{return json.readValue(text,type);}catch(Exception e){throw new IllegalStateException(e);}}
}
