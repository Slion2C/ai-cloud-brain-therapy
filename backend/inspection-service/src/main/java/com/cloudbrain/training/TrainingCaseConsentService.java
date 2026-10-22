package com.cloudbrain.training;

import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;

/** Patient authorization gate for real de-identified training cases. */
@Service
public class TrainingCaseConsentService {
    public static final String TEXT = "TEXT";
    public static final String MEDIA = "MEDIA";
    public static final String AI_PROCESSING = "AI_PROCESSING";
    public static final String TERMS_VERSION = TrainingCaseConsentRequest.TERMS_VERSION;
    public static final String TERMS_HASH = sha256("training-consent-v1|internal-student-training|TEXT|MEDIA|AI_PROCESSING");
    private static final Set<String> SCOPES = Set.of(TEXT, MEDIA, AI_PROCESSING);
    private static final Set<String> ACTIVE = Set.of(TrainingCaseConsentRequest.PENDING, TrainingCaseConsentRequest.CONSENTED);
    private static final int EXPIRY_DAYS = 7;

    public record ScopeRequest(List<String> scopes) {}
    public record ConsentSummary(Long id, Long caseId, String caseCode, String title, String caseType,
                                 List<String> scopes, List<String> grantedScopes, String status,
                                 int caseRevision, String termsVersion, LocalDateTime requestedAt,
                                 LocalDateTime expiresAt, LocalDateTime decidedAt, String decisionReason) {}
    public record ConsentDetail(Long id, Long caseId, String caseCode, String title, String caseType,
                                List<String> requestedScopes, List<String> grantedScopes, String status,
                                int caseRevision, String termsVersion, LocalDateTime requestedAt,
                                LocalDateTime expiresAt, LocalDateTime decidedAt, String decisionReason,
                                String previewText, int mediaCount, String termsText, String withdrawalText) {}
    public record Decision(String decision, List<String> scopes) {}

    private final TrainingCaseRepository cases;
    private final TrainingCaseConsentRepository consents;
    private final TrainingCaseStageRepository stages;
    private final NotificationInternalClient notifications;
    private final AttachmentStorageService storage;
    private final ObjectMapper json;
    private final TrainingAttemptRepository attempts;
    private final TrainingAiNoteRepository notes;
    private final TrainingAiReportRepository reports;
    private final TransactionTemplate tx;

    public TrainingCaseConsentService(TrainingCaseRepository cases,
                                      TrainingCaseConsentRepository consents,
                                      TrainingCaseStageRepository stages,
                                      NotificationInternalClient notifications,
                                      AttachmentStorageService storage,
                                      ObjectMapper json,
                                      TrainingAttemptRepository attempts,
                                      TrainingAiNoteRepository notes,
                                      TrainingAiReportRepository reports,
                                      PlatformTransactionManager tm) {
        this.cases = cases;
        this.consents = consents;
        this.stages = stages;
        this.notifications = notifications;
        this.storage = storage;
        this.json = json;
        this.attempts = attempts;
        this.notes = notes;
        this.reports = reports;
        this.tx = new TransactionTemplate(tm);
    }

    public ConsentSummary request(DoctorAccount doctor, Long caseId, ScopeRequest input) {
        requireTeacher(doctor);
        Set<String> scopes = normalizeScopes(input == null ? null : input.scopes());
        TrainingCaseConsentRequest request = tx.execute(status -> {
            TrainingCase c = ownDraft(doctor, caseId);
            requireRealCase(c);
            if (c.getConsentPatientId() == null) throw new BusinessException("该案例缺少可验证的患者来源");
            if (c.getPrivacyConfirmedAt() == null) throw new BusinessException("请先完成教师隐私核对");
            if(c.isCapturedVisit() && c.getMediaReviewConfirmedAt()==null && hasPendingMediaReview(c))
                throw new BusinessException("请先逐张完成影像媒体复核，再申请患者授权");
            List<String> privacyHits = privacyHits(c);
            if (c.getPrivacyJson() == null || c.getPrivacyJson().isBlank()) {
                throw new BusinessException("当前案例尚未完成隐私扫描，不能申请患者授权");
            }
            if (!privacyHits.isEmpty()) throw new BusinessException("隐私扫描发现未脱敏内容，请先修改：" + String.join("、", privacyHits));
            if (!scopes.containsAll(requiredScopes(c))) throw new BusinessException("申请范围必须覆盖当前案例所需的文字、媒体和 AI 处理范围");
            expirePending(statusNow());
            String hash = contentHash(c);
            List<TrainingCaseConsentRequest> existing = consents.findForCaseRevision(c.getId(), c.getContentRevision(), ACTIVE);
            for (TrainingCaseConsentRequest old : existing) {
                if (TrainingCaseConsentRequest.PENDING.equals(old.getStatus())) {
                    throw new BusinessException("该案例版本已有待处理授权申请");
                }
                if (TrainingCaseConsentRequest.CONSENTED.equals(old.getStatus()) && hash.equals(old.getContentHash())) {
                    throw new BusinessException("该案例版本已有有效患者授权");
                }
            }
            boolean declined = consents.findByCaseIdOrderByRequestedAtDesc(c.getId()).stream()
                    .anyMatch(old -> old.getCaseRevision() == c.getContentRevision()
                            && TrainingCaseConsentRequest.DECLINED.equals(old.getStatus()));
            if (declined) throw new BusinessException("患者已拒绝该案例版本，不能重复催促授权");
            LocalDateTime now = LocalDateTime.now();
            TrainingCaseConsentRequest created = new TrainingCaseConsentRequest(c.getId(), c.getContentRevision(), hash,
                    c.getConsentPatientId(), c.getConsentRegistrationId(), c.getConsentSourceOrderId(), c.getConsentSourceTaskId(),
                    encodeScopes(scopes), TERMS_VERSION, doctor.getId(), now, now.plusDays(EXPIRY_DAYS));
            return consents.saveAndFlush(created);
        });
        if (request == null) throw new BusinessException("授权申请创建失败");
        try {
            notifications.create(new NotificationInternalClient.CreateNotificationRequest(
                    "PATIENT", request.getPatientId(), "TRAINING_CONSENT_REQUEST",
                    "教学案例使用申请", "有一项教学案例使用申请待确认，请登录患者端查看详情。"));
        } catch (RuntimeException ignored) {
            // Notification delivery is best effort; the durable request remains actionable in the patient portal.
        }
        return summary(request);
    }

    public ConsentSummary teacherStatus(DoctorAccount doctor, Long caseId) {
        requireTeacher(doctor);
        TrainingCaseConsentRequest latest = tx.execute(status -> {
            ownDraftOrPublished(doctor, caseId);
            expirePending(statusNow());
            return consents.findByCaseIdOrderByRequestedAtDesc(caseId).stream().findFirst().orElse(null);
        });
        return latest == null ? null : summary(latest);
    }

    public List<ConsentSummary> patientList(Long patientId) {
        if (patientId == null) throw new BusinessException(401, "未登录患者");
        return tx.execute(status -> {
            expirePending(statusNow());
            return consents.findByPatientIdOrderByRequestedAtDesc(patientId).stream().map(this::patientSummary).toList();
        });
    }

    public ConsentDetail patientDetail(Long patientId, Long requestId) {
        return tx.execute(status -> {
            TrainingCaseConsentRequest request = owned(patientId, requestId);
            expireIfNeeded(request);
            TrainingCase c = cases.findById(request.getCaseId()).orElseThrow(() -> new BusinessException(404, "授权案例不存在"));
            return patientDetailView(request, c);
        });
    }

    public ConsentSummary decide(Long patientId, Long requestId, Decision input) {
        if (patientId == null) throw new BusinessException(401, "未登录患者");
        TrainingCaseConsentRequest latest = tx.execute(status -> {
            // Lock in case-then-request order, matching teacher edits that supersede consent rows.
            // This prevents a patient decision racing a content update from deadlocking or publishing stale consent.
            TrainingCaseConsentRequest snapshot = owned(patientId, requestId);
            TrainingCase c = lockCase(snapshot.getCaseId());
            TrainingCaseConsentRequest request = consents.lockOwned(requestId, patientId)
                    .orElseThrow(() -> new BusinessException(404, "授权申请不存在"));
            expireIfNeeded(request);
            if (!TrainingCaseConsentRequest.PENDING.equals(request.getStatus())) {
                throw new BusinessException("该授权申请已处理或已过期");
            }
            if (c.getContentRevision() != request.getCaseRevision() || !contentHash(c).equals(request.getContentHash())) {
                request.supersede();
                consents.save(request);
                throw new BusinessException("案例内容已变化，请等待新的授权申请");
            }
            if (!TERMS_HASH.equals(request.getTermsHash())) throw new BusinessException("授权条款版本已更新，请重新申请");
            String decision = input == null || input.decision() == null ? "" : input.decision().strip().toUpperCase(Locale.ROOT);
            if ("DECLINE".equals(decision)) {
                request.decline("患者拒绝授权");
            } else if ("CONSENT".equals(decision)) {
                Set<String> requested = new LinkedHashSet<>(parseScopes(request.getScopesJson()));
                Set<String> granted = normalizeScopes(input.scopes());
                if (!requested.containsAll(granted) || granted.isEmpty()) {
                    throw new BusinessException("授权范围无效或未覆盖当前案例所需范围");
                }
                // A patient may decline an optional scope, but every scope required by the published case is mandatory.
                if (!granted.containsAll(minimumScopes(c))) throw new BusinessException("请勾选案例发布所需的文字范围");
                request.replaceScopes(encodeScopes(granted));
                request.consent();
            } else {
                throw new BusinessException("决定只能是同意或拒绝");
            }
            return consents.saveAndFlush(request);
        });
        return summary(latest);
    }

    public ConsentSummary withdraw(Long patientId, Long requestId) {
        if (patientId == null) throw new BusinessException(401, "未登录患者");
        TrainingCaseConsentRequest withdrawn = tx.execute(status -> {
            // Keep the same lock order as case edits and patient decisions.
            TrainingCaseConsentRequest snapshot = owned(patientId, requestId);
            TrainingCase c = lockCase(snapshot.getCaseId());
            TrainingCaseConsentRequest request = consents.lockOwned(requestId, patientId)
                    .orElseThrow(() -> new BusinessException(404, "授权申请不存在"));
            expireIfNeeded(request);
            if (!TrainingCaseConsentRequest.CONSENTED.equals(request.getStatus())) {
                throw new BusinessException("只有有效授权可以撤回");
            }
            request.withdraw();
            request.clearSourceReferences();
            c.state("RETIRED");
            deleteMedia(c);
            purgeCase(c);
            for (TrainingCaseStage stage : stages.findByCaseIdOrderByStageNoAsc(c.getId())) stage.purge();
            notes.deleteByCaseId(c.getId());
            // A report is an aggregate over a student's submitted attempts and has no case foreign key.
            // Invalidate reports for students who attempted this case so stale prose cannot continue to
            // describe withdrawn material, while preserving reports belonging to unaffected students.
            List<Long> affectedStudents = casesAttemptedBy(c.getId());
            if (!affectedStudents.isEmpty()) reports.deleteByStudentIdIn(affectedStudents);
            consents.save(request);
            cases.save(c);
            return request;
        });
        return summary(withdrawn);
    }

    public void expirePending() {
        tx.executeWithoutResult(status -> expirePending(LocalDateTime.now()));
    }

    public void supersedeForRevision(Long caseId, int revision) {
        consents.findByCaseIdOrderByRequestedAtDesc(caseId).stream()
                .filter(r -> r.getCaseRevision() < revision && ACTIVE.contains(r.getStatus()))
                .forEach(r -> { r.supersede(); consents.save(r); });
    }

    public void requirePublishable(TrainingCase c) {
        if (!needsPatientConsent(c)) return;
        expirePending(LocalDateTime.now());
        String hash = contentHash(c);
        List<TrainingCaseConsentRequest> current = consents.findForCaseRevision(c.getId(), c.getContentRevision(),
                Set.of(TrainingCaseConsentRequest.CONSENTED));
        boolean valid = current.stream().anyMatch(r -> hash.equals(r.getContentHash())
                && parseScopes(r.getGrantedScopesJson()).containsAll(minimumScopes(c)));
        if (!valid) throw new BusinessException("发布前必须取得当前案例版本的患者授权");
    }

    /** Effective scopes for a currently published case. Student responses use this to omit ungranted media. */
    public Set<String> grantedScopes(TrainingCase c) {
        if (!needsPatientConsent(c)) return Set.of(TEXT, MEDIA, AI_PROCESSING);
        expirePending(LocalDateTime.now());
        String hash = contentHash(c);
        return consents.findForCaseRevision(c.getId(), c.getContentRevision(), Set.of(TrainingCaseConsentRequest.CONSENTED)).stream()
                .filter(r -> hash.equals(r.getContentHash()))
                .findFirst()
                .map(r -> Set.copyOf(parseScopes(r.getGrantedScopesJson())))
                .orElseGet(Set::of);
    }

    public String contentHash(TrainingCase c) {
        StringBuilder value = new StringBuilder();
        value.append(Objects.toString(c.getTitle(), "")).append('|')
                .append(Objects.toString(c.getCaseCode(), "")).append('|')
                .append(Objects.toString(c.getProfile(), "")).append('|')
                .append(Objects.toString(c.getCategory(), "")).append('|')
                .append(Objects.toString(c.getCaseType(), "")).append('|')
                .append(Objects.toString(c.getTopic(), "")).append('|')
                .append(Objects.toString(c.getDifficulty(), "")).append('|')
                .append(Objects.toString(c.getGroupCode(), "")).append('|')
                .append(Objects.toString(c.getOrigin(), "")).append('|')
                .append(Objects.toString(c.getProvenanceType(), "")).append('|')
                .append(Objects.toString(c.getSourcesJson(), "")).append('|')
                .append(Objects.toString(c.getAiFindingsJson(), "")).append('|')
                .append(Objects.toString(c.getAiQualityJson(), "")).append('|')
                .append(Objects.toString(c.getTeacherFindingsJson(), "")).append('|')
                .append(Objects.toString(c.getAnswerKeyJson(), "")).append('|')
                .append(Objects.toString(c.getMediaJson(), "")).append('|')
                .append(Objects.toString(c.getDisagreementNote(), "")).append('|')
                .append(Objects.toString(c.getProvenance(), "")).append('|')
                .append(Objects.toString(c.getDerivationNote(), ""));
        for (TrainingCaseStage stage : stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
            value.append('#').append(stage.getStageNo()).append('|').append(stage.getContentJson()).append('|').append(stage.getKeyJson());
        }
        return sha256(value.toString());
    }

    public ConsentDetail detailFor(TrainingCaseConsentRequest request) {
        TrainingCase c = cases.findById(request.getCaseId()).orElseThrow(() -> new BusinessException(404, "授权案例不存在"));
        return detail(request, c);
    }

    public TrainingCaseConsentRequest latestEntity(Long caseId) {
        return consents.findByCaseIdOrderByRequestedAtDesc(caseId).stream().findFirst().orElse(null);
    }

    private ConsentDetail detail(TrainingCaseConsentRequest request, TrainingCase c) {
        int mediaCount = 0;
        try { mediaCount = decodeMedia(c.getMediaJson()).size(); } catch (RuntimeException ignored) { }
        String preview = "该案例由教师整理为脱敏教学材料，仅供登录学生端内部实训使用。";
        if (c.getProfile() != null && !c.getProfile().isBlank()) preview += " 教学类型：" + c.getProfile() + "。";
        if (c.getCaseType() != null && !c.getCaseType().isBlank()) preview += " 内容形式：" + c.getCaseType() + "。";
        if (mediaCount > 0) preview += "包含" + mediaCount + "项影像或检验媒体。";
        String terms = "仅用于登录学生端内部教学实训，不用于互联网公开展示。未选择的授权范围不会被系统使用。";
        String withdrawal = "患者可在授权仍有效时随时撤回；撤回后案例将停止用于新的学生作答，并清理教学派生数据。";
        return new ConsentDetail(request.getId(), c.getId(), c.getCaseCode(), c.getTitle(), c.getCaseType(),
                parseScopes(request.getScopesJson()), parseScopes(request.getGrantedScopesJson()), request.getStatus(),
                request.getCaseRevision(), request.getTermsVersion(), request.getRequestedAt(), request.getExpiresAt(),
                request.getDecidedAt(), request.getDecisionReason(), preview, mediaCount, terms, withdrawal);
    }

    private TrainingCaseConsentRequest owned(Long patientId, Long id) {
        return consents.findByIdAndPatientId(id, patientId).orElseThrow(() -> new BusinessException(404, "授权申请不存在"));
    }

    /** Keep the pessimistic lock in production while allowing lightweight repository fakes to fall back to findById. */
    private TrainingCase lockCase(Long id) {
        return cases.lock(id).orElseGet(() -> cases.findById(id).orElseThrow(() -> new BusinessException(404, "授权案例不存在")));
    }

    private TrainingCase ownDraft(DoctorAccount d, Long id) {
        TrainingCase c = lockCase(id);
        if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能操作自己创建的案例");
        if (!"DRAFT".equals(c.getStatus())) throw new BusinessException("只有草稿案例可以申请授权");
        return c;
    }

    private TrainingCase ownDraftOrPublished(DoctorAccount d, Long id) {
        TrainingCase c = lockCase(id);
        if (!Objects.equals(c.getCreatedBy(), d.getId())) throw new BusinessException(403, "只能查看自己创建的案例");
        return c;
    }

    private static void requireRealCase(TrainingCase c) {
        if (!"AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType())) throw new BusinessException("只有已授权脱敏病例需要患者授权");
    }

    private static void requireTeacher(DoctorAccount d) {
        if (d == null || !Boolean.TRUE.equals(d.getEnabled()) || !TrainingService.TEACHER_ROLES.contains(d.getRoleId()))
            throw new BusinessException(403, "需要临床医生（教师）权限");
    }

    private ConsentSummary summary(TrainingCaseConsentRequest r) {
        TrainingCase c = cases.findById(r.getCaseId()).orElse(null);
        return new ConsentSummary(r.getId(), r.getCaseId(), c == null ? null : c.getCaseCode(), c == null ? null : c.getTitle(),
                c == null ? null : c.getCaseType(), parseScopes(r.getScopesJson()),
                TrainingCaseConsentRequest.CONSENTED.equals(r.getStatus()) ? parseScopes(r.getGrantedScopesJson()) : List.of(),
                r.getStatus(), r.getCaseRevision(), r.getTermsVersion(), r.getRequestedAt(), r.getExpiresAt(),
                r.getDecidedAt(), r.getDecisionReason());
    }

    private ConsentSummary patientSummary(TrainingCaseConsentRequest r) {
        ConsentSummary value = summary(r);
        return new ConsentSummary(value.id(), value.caseId(), value.caseCode(), "脱敏教学案例", value.caseType(),
                value.scopes(), value.grantedScopes(), value.status(), value.caseRevision(), value.termsVersion(),
                value.requestedAt(), value.expiresAt(), value.decidedAt(), value.decisionReason());
    }

    private ConsentDetail patientDetailView(TrainingCaseConsentRequest r, TrainingCase c) {
        ConsentDetail value = detail(r, c);
        return new ConsentDetail(value.id(), value.caseId(), value.caseCode(), "脱敏教学案例", value.caseType(),
                value.requestedScopes(), value.grantedScopes(), value.status(), value.caseRevision(), value.termsVersion(),
                value.requestedAt(), value.expiresAt(), value.decidedAt(), value.decisionReason(), value.previewText(), value.mediaCount(),
                value.termsText(), value.withdrawalText());
    }

    private void expirePending(LocalDateTime now) {
        for (TrainingCaseConsentRequest r : consents.findExpired(now)) {
            boolean wasConsented = TrainingCaseConsentRequest.CONSENTED.equals(r.getStatus());
            r.expire();
            if (wasConsented) retireExpiredCase(r.getCaseId());
            consents.save(r);
        }
    }

    private void expireIfNeeded(TrainingCaseConsentRequest r) {
        if ((TrainingCaseConsentRequest.PENDING.equals(r.getStatus()) || TrainingCaseConsentRequest.CONSENTED.equals(r.getStatus()))
                && !r.getExpiresAt().isAfter(LocalDateTime.now())) {
            boolean wasConsented = TrainingCaseConsentRequest.CONSENTED.equals(r.getStatus());
            r.expire(); consents.save(r);
            if (wasConsented) retireExpiredCase(r.getCaseId());
        }
    }

    /** Expiration invalidates already-published material just like withdrawal. */
    private void retireExpiredCase(Long caseId) {
        TrainingCase c = cases.lock(caseId).orElseGet(() -> cases.findById(caseId).orElse(null));
        if (c == null || !"PUBLISHED".equals(c.getStatus())) return;
        c.state("RETIRED");
        deleteMedia(c);
        purgeCase(c);
        for (TrainingCaseStage stage : stages.findByCaseIdOrderByStageNoAsc(c.getId())) stage.purge();
        notes.deleteByCaseId(c.getId());
        List<Long> affectedStudents = casesAttemptedBy(c.getId());
        if (!affectedStudents.isEmpty()) reports.deleteByStudentIdIn(affectedStudents);
        cases.save(c);
    }

    private Set<String> requiredScopes(TrainingCase c) {
        if(c.isCapturedVisit()) return Set.of(TEXT,MEDIA,AI_PROCESSING);
        return Set.of(TEXT);
    }

    private Set<String> minimumScopes(TrainingCase c) {
        return requiredScopes(c);
    }

    /** True only while the current case revision has a non-expired, hash-matching text authorization. */
    /** Captured cases already passed server-side de-identification, so patient consent is not required. */
    private boolean needsPatientConsent(TrainingCase c) {
        return c != null && "AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType()) && !c.isCapturedVisit();
    }

    public boolean studentVisible(TrainingCase c) {
        if (!needsPatientConsent(c)) return true;
        expirePending(LocalDateTime.now());
        String hash = contentHash(c);
        return consents.findForCaseRevision(c.getId(), c.getContentRevision(), Set.of(TrainingCaseConsentRequest.CONSENTED)).stream()
                .anyMatch(r -> hash.equals(r.getContentHash()) && parseScopes(r.getGrantedScopesJson()).containsAll(minimumScopes(c)));
    }

    private Set<String> normalizeScopes(Collection<String> values) {
        if (values == null || values.isEmpty()) throw new BusinessException("请选择授权范围");
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String value : values) {
            String normalized = Objects.toString(value, "").strip().toUpperCase(Locale.ROOT);
            if (!SCOPES.contains(normalized)) throw new BusinessException("授权范围无效");
            out.add(normalized);
        }
        return out;
    }

    private List<String> parseScopes(String text) {
        try { return json.readValue(text, new TypeReference<List<String>>() {}); }
        catch (Exception e) { throw new BusinessException("授权范围数据损坏"); }
    }

    private String encodeScopes(Collection<String> values) {
        try { return json.writeValueAsString(new ArrayList<>(values)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private List<StagedContracts.Media> decodeMedia(String text) {
        if (text == null || text.isBlank()) return List.of();
        try { return json.readValue(text, new TypeReference<List<StagedContracts.Media>>() {}); }
        catch (Exception e) { return List.of(); }
    }

    private void deleteMedia(TrainingCase c) {
        for (StagedContracts.Media media : decodeMedia(c.getMediaJson())) {
            // Only delete copies created for teaching. A malformed or legacy reference must never
            // turn a withdrawal into deletion of an original clinical attachment.
            if (media != null && media.bucket() != null && media.key() != null
                    && (media.key().startsWith("training/") || media.key().startsWith("training-quarantine/"))) storage.deleteObject(media.bucket(), media.key());
        }
    }

    /** Re-run the salted privacy scan at authorization time; teacher confirmation alone is stale after edits. */
    private boolean hasPendingMediaReview(TrainingCase c) {
        if (c.getPrivacyJson() == null || c.getPrivacyJson().isBlank()) return false;
        try {
            StagedContracts.Privacy privacy = json.readValue(c.getPrivacyJson(), new TypeReference<>() {});
            return Objects.requireNonNullElse(privacy.mediaIssues(), List.<String>of()).stream()
                    .anyMatch(issue -> issue.endsWith("MEDIA_REVIEW_REQUIRED"));
        } catch (Exception e) {
            return true;
        }
    }

    private List<String> privacyHits(TrainingCase c) {
        if (c.getPrivacyJson() == null || c.getPrivacyJson().isBlank()) return List.of();
        try {
            StagedContracts.Privacy privacy = json.readValue(c.getPrivacyJson(), new TypeReference<>() {});
            List<String> out = new ArrayList<>();
            Map<String, String> texts = new LinkedHashMap<>();
            texts.put("标题", c.getTitle());
            texts.put("来源说明", c.getProvenance());
            texts.put("派生说明", c.getDerivationNote());
            texts.put("分歧说明", c.getDisagreementNote());
            texts.put("所见答案键", c.getAnswerKeyJson());
            texts.forEach((label, value) -> { if (TrainingPrivacy.contains(privacy, value)) out.add(label); });
            out.addAll(TrainingPrivacy.hits(privacy, "来源资料", tree(c.getSourcesJson())));
            out.addAll(TrainingPrivacy.hits(privacy, "AI所见", tree(c.getAiFindingsJson())));
            out.addAll(TrainingPrivacy.hits(privacy, "质量信息", tree(c.getAiQualityJson())));
            out.addAll(TrainingPrivacy.hits(privacy, "教师所见", tree(c.getTeacherFindingsJson())));
            for (TrainingCaseStage stage : stages.findByCaseIdOrderByStageNoAsc(c.getId())) {
                out.addAll(TrainingPrivacy.hits(privacy, "阶段" + stage.getStageNo() + "内容", tree(stage.getContentJson())));
                out.addAll(TrainingPrivacy.hits(privacy, "阶段" + stage.getStageNo() + "答案", tree(stage.getKeyJson())));
            }
            // Text-layer hits remain privacy findings. Raster images are represented
            // by MEDIA_REVIEW_REQUIRED and are cleared only after the teacher's
            // explicit media review acknowledgement.
            if(c.getMediaReviewConfirmedAt()==null) {
                out.addAll(Objects.requireNonNullElse(privacy.mediaIssues(), List.<String>of()).stream()
                        .filter(issue -> issue.endsWith("MEDIA_REVIEW_REQUIRED")).toList());
            }
            out.addAll(Objects.requireNonNullElse(privacy.mediaIssues(), List.<String>of()).stream()
                    .filter(issue -> !issue.endsWith("MEDIA_REVIEW_REQUIRED")).toList());
            return out.stream().distinct().toList();
        } catch (Exception e) {
            throw new BusinessException("隐私扫描数据损坏，不能申请患者授权");
        }
    }

    private JsonNode tree(String value) {
        if (value == null || value.isBlank()) return json.createObjectNode();
        try { return json.readTree(value); } catch (Exception e) { return json.getNodeFactory().textNode(value); }
    }

    private void purgeCase(TrainingCase c) { c.purgeStudentContent(); }

    private List<Long> casesAttemptedBy(Long caseId) {
        return casesAttempts(caseId).stream().map(TrainingAttempt::getStudentId).filter(Objects::nonNull).distinct().toList();
    }

    private List<TrainingAttempt> casesAttempts(Long caseId) {
        return attempts.findByCaseId(caseId);
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static LocalDateTime statusNow() { return LocalDateTime.now(); }
}
