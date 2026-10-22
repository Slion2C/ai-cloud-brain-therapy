package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Medical review of training cases (V59). A clinical teacher other than the author signs each case off. The review
 * records a fingerprint of the case content (stem, keys, stages); once that content changes, the case needs review
 * again. Publishing or regrouping does not. The coverage report only counts published cases per track and topic — it
 * does not claim to cover any syllabus, which teaching staff have to map themselves.
 */
@Component
public class TrainingMedicalReview {
    public record Review(long id, long caseId, String reviewerName, String reviewerTitle, String verdict, String note, LocalDateTime createdAt) {}
    /** status: UNREVIEWED, APPROVED, CHANGES_REQUESTED, or STALE (approved, content changed since). */
    public record CaseReview(long caseId, String caseCode, String title, String caseType, String track, String topic, String topicLabel,
                             String caseStatus, String status, Review latest, Long createdBy) {}
    /** Result of asking the other clinical teachers to sign a case. */
    public record Notice(boolean notified, String preferredReviewerName) {}
    /** What the author should see while waiting: status, the latest note, and who was asked first. */
    public record AuthorView(String status, String note, String preferredReviewerName) {}
    public record Input(String verdict, String note) {}
    public record TopicCoverage(String track, String topic, String topicLabel, long published, long approved) {}
    /** Topics with no published case in a track. Only multi-specialty tracks are checked; imaging and ECG are single-domain. */
    public record TrackGap(String track, String trackLabel, List<String> topics) {}
    public record Coverage(List<TopicCoverage> rows, List<TrackGap> gaps, long published, long approved) {}
    static final List<String> GAP_TRACKS = List.of("CLINICAL", "LAB");

    static final Set<String> VERDICTS = Set.of("APPROVED", "CHANGES_REQUESTED");
    private final JdbcTemplate db;
    @Autowired private TrainingCaseRepository cases;
    @Autowired private TrainingCaseConsentService consents;
    @Autowired(required = false) private NotificationInternalClient notifications;

    public TrainingMedicalReview(JdbcTemplate db) {
        this.db = db;
    }

    private record Row(long id, String code, String title, String type, String track, String topic, String status, Long createdBy, String hash) {}
    private record Latest(Review review, String hash) {}

    private List<Row> rows(Long onlyId) {
        Map<Long, StringBuilder> stages = new HashMap<>();
        Object[] args = onlyId == null ? new Object[0] : new Object[]{onlyId};
        db.query("SELECT case_id, stage_no, content_json, key_json FROM training_case_stage" + (onlyId == null ? "" : " WHERE case_id=?")
                + " ORDER BY case_id, stage_no", rs -> {
            stages.computeIfAbsent(rs.getLong(1), k -> new StringBuilder()).append('#').append(rs.getInt(2)).append('|')
                    .append(rs.getString(3)).append('|').append(rs.getString(4));
        }, args);
        return db.query("SELECT id,case_code,title,case_type,track,topic,status,created_by,sources_json,ai_findings_json,teacher_findings_json,"
                        + "answer_key_json,media_json FROM training_case WHERE status<>'RETIRED'" + (onlyId == null ? "" : " AND id=?")
                        + " ORDER BY track, topic, case_code",
                (rs, n) -> {
                    long id = rs.getLong(1);
                    long by = rs.getLong(8);
                    Long createdBy = rs.wasNull() ? null : by;
                    String content = String.join("|", Objects.toString(rs.getString(3), ""), Objects.toString(rs.getString(9), ""),
                            Objects.toString(rs.getString(10), ""), Objects.toString(rs.getString(11), ""), Objects.toString(rs.getString(12), ""),
                            Objects.toString(rs.getString(13), ""), Objects.toString(stages.get(id), ""));
                    return new Row(id, rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7),
                            createdBy, sha256(content));
                }, args);
    }

    private Map<Long, Latest> latest() {
        Map<Long, Latest> out = new HashMap<>();
        db.query("SELECT r.id,r.case_id,r.reviewer_name,r.reviewer_title,r.verdict,r.note,r.created_at,r.content_hash FROM training_case_review r "
                + "JOIN (SELECT case_id, MAX(id) id FROM training_case_review GROUP BY case_id) m ON m.id=r.id", rs -> {
            Review r = review(rs);
            out.put(r.caseId(), new Latest(r, rs.getString(8)));
        });
        return out;
    }

    private static Review review(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Review(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                rs.getTimestamp(7).toLocalDateTime());
    }

    private static CaseReview view(Row c, Latest l) {
        return new CaseReview(c.id(), c.code(), c.title(), c.type(), c.track(), c.topic(), TrainingService.TOPICS.getOrDefault(c.topic(), c.topic()),
                c.status(), status(l == null ? null : l.review().verdict(), l == null ? null : l.hash(), c.hash()), l == null ? null : l.review(), c.createdBy());
    }

    static String status(String verdict, String reviewedHash, String currentHash) {
        if (verdict == null) return "UNREVIEWED";
        if ("APPROVED".equals(verdict) && !Objects.equals(reviewedHash, currentHash)) return "STALE";
        return verdict;
    }

    public List<CaseReview> list(DoctorAccount d) {
        requireTeacher(d);
        Map<Long, Latest> latest = latest();
        return rows(null).stream().map(c -> view(c, latest.get(c.id()))).toList();
    }

    @Transactional
    public CaseReview review(DoctorAccount d, Long caseId, Input input) {
        requireTeacher(d);
        String verdict = input == null || input.verdict() == null ? "" : input.verdict().strip().toUpperCase(Locale.ROOT);
        if (!VERDICTS.contains(verdict)) throw new BusinessException("审核结论只能是通过或需修改");
        String note = input.note() == null ? "" : input.note().strip();
        if (note.length() > 1000) throw new BusinessException("审核意见最多1000字");
        if ("CHANGES_REQUESTED".equals(verdict) && note.isEmpty()) throw new BusinessException("需修改时请写明审核意见");
        List<Row> found = rows(caseId);
        if (found.isEmpty()) throw new BusinessException(404, "案例不存在或已下线");
        Row c = found.get(0);
        if (Objects.equals(c.createdBy(), d.getId())) throw new BusinessException("不能审核自己出的题，请由其他临床教师审核");
        TrainingCase entity=cases.lock(caseId).orElseThrow(() -> new BusinessException(404,"案例不存在"));
        if(entity.isCapturedVisit() && entity.getPrivacyConfirmedAt()==null)
            throw new BusinessException("真实采集病例须先完成人工隐私核对");
        if(entity.isCapturedVisit()) consents.requirePublishable(entity);
        db.update("INSERT INTO training_case_review(case_id,reviewer_id,reviewer_name,reviewer_title,verdict,note,content_hash) VALUES(?,?,?,?,?,?,?)",
                caseId, d.getId(), Objects.toString(d.getName(), "未记录"), d.getTitle(), verdict, note.isEmpty() ? null : note, c.hash());
        return view(c, latest().get(caseId));
    }

    /** Picks one stable teacher to name first. Any other teacher may still sign. */
    static int preferredIndex(long caseId, int size) {
        if (size <= 0) return -1;
        return Math.floorMod(caseId, size);
    }

    /**
     * Tells every other clinical teacher that this case is waiting for a signature.
     * The same content is announced once; a later edit sends a new notice.
     */
    public Notice notifyReviewers(DoctorAccount author, long caseId) {
        List<Row> found = rows(caseId);
        if (found.isEmpty()) throw new BusinessException(404, "案例不存在或已下线");
        Row c = found.get(0);
        List<TeacherRef> others = otherTeachers(author.getId());
        if (others.isEmpty() || notifications == null) return new Notice(false, null);
        TeacherRef preferred = others.get(preferredIndex(caseId, others.size()));
        try { ensureNoticeTable(); } catch (RuntimeException ignored) { /* the migration may already own the table */ }
        if (c.hash().equals(savedNoticeHash(caseId))) return new Notice(false, preferred.name());
        String authorName = author.getName() == null || author.getName().isBlank() ? "一位临床教师" : author.getName();
        String title = "实训题待审核 " + c.code();
        String content = "reviewCase=" + caseId + "\n" + authorName + "的实训题 " + c.code()
                + " 等待医学审核。请" + preferred.name() + "优先审核，其他临床教师也可以签名。";
        int sent = 0;
        for (TeacherRef teacher : others) {
            try {
                notifications.create(new NotificationInternalClient.CreateNotificationRequest(
                        "DOCTOR", teacher.id(), "TRAINING_REVIEW_REQUEST", title, content));
                sent++;
            } catch (RuntimeException ignored) {
                // One unreachable inbox must not block the others or the author's request.
            }
        }
        if (sent > 0) {
            db.update("""
                    INSERT INTO training_review_notice(case_id, content_hash, preferred_reviewer_id, notified_at)
                    VALUES(?,?,?,CURRENT_TIMESTAMP(6))
                    ON DUPLICATE KEY UPDATE content_hash=VALUES(content_hash), preferred_reviewer_id=VALUES(preferred_reviewer_id), notified_at=CURRENT_TIMESTAMP(6)
                    """, caseId, c.hash(), preferred.id());
        }
        return new Notice(sent > 0, preferred.name());
    }

    public AuthorView authorView(long caseId) {
        List<Row> found = rows(caseId);
        if (found.isEmpty()) return new AuthorView(null, null, null);
        Row c = found.get(0);
        Latest latestReview = latest().get(caseId);
        String status = status(latestReview == null ? null : latestReview.review().verdict(), latestReview == null ? null : latestReview.hash(), c.hash());
        String note = latestReview == null ? null : latestReview.review().note();
        return new AuthorView(status, note, preferredName(caseId));
    }

    private String preferredName(long caseId) {
        try {
            List<String> names = db.query("""
                    SELECT a.name FROM training_review_notice n
                    JOIN doctor_account a ON a.id = n.preferred_reviewer_id
                    WHERE n.case_id=?
                    """, (rs, n) -> rs.getString(1), caseId);
            return names.isEmpty() ? null : names.get(0);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private String savedNoticeHash(long caseId) {
        try {
            List<String> hashes = db.query("SELECT content_hash FROM training_review_notice WHERE case_id=?",
                    (rs, n) -> rs.getString(1), caseId);
            return hashes.isEmpty() ? null : hashes.get(0);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private void ensureNoticeTable() {
        db.execute("""
                CREATE TABLE IF NOT EXISTS training_review_notice (
                    case_id BIGINT NOT NULL PRIMARY KEY,
                    content_hash CHAR(64) NOT NULL,
                    preferred_reviewer_id BIGINT NULL,
                    notified_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
                )
                """);
    }

    private List<TeacherRef> otherTeachers(Long authorId) {
        return db.query("""
                SELECT id, name FROM doctor_account
                WHERE enabled=1 AND role_id IN ('doctor','exam','lab') AND id<>?
                ORDER BY id
                """, (rs, n) -> new TeacherRef(rs.getLong(1), Objects.toString(rs.getString(2), "临床教师")), authorId);
    }

    private record TeacherRef(long id, String name) {}

    /** Publication gate used for cases that require a second clinical teacher's sign-off. */
    public boolean approved(Long caseId) {
        List<Row> found = rows(caseId);
        if (found.isEmpty()) return false;
        Latest latestReview = latest().get(caseId);
        return latestReview != null && "APPROVED".equals(status(latestReview.review().verdict(), latestReview.hash(), found.get(0).hash()));
    }

    public List<Review> history(DoctorAccount d, Long caseId) {
        requireTeacher(d);
        return db.query("SELECT id,case_id,reviewer_name,reviewer_title,verdict,note,created_at FROM training_case_review WHERE case_id=? ORDER BY id DESC",
                (rs, n) -> review(rs), caseId);
    }

    /** Published cases per track and topic, with how many carry a current approval. */
    public Coverage coverage(DoctorAccount d) {
        return coverage(list(d));
    }

    static Coverage coverage(List<CaseReview> cases) {
        List<CaseReview> published = cases.stream().filter(c -> "PUBLISHED".equals(c.caseStatus())).toList();
        Map<String, long[]> counts = new TreeMap<>();
        for (CaseReview c : published) {
            long[] v = counts.computeIfAbsent(Objects.toString(c.track(), "-") + "|" + Objects.toString(c.topic(), "-"), k -> new long[2]);
            v[0]++;
            if ("APPROVED".equals(c.status())) v[1]++;
        }
        List<TopicCoverage> rows = counts.entrySet().stream().map(e -> {
            String[] k = e.getKey().split("\\|", 2);
            return new TopicCoverage(k[0], k[1], TrainingService.TOPICS.getOrDefault(k[1], k[1]), e.getValue()[0], e.getValue()[1]);
        }).toList();
        List<TrackGap> gaps = GAP_TRACKS.stream().map(track -> new TrackGap(track, TrainingService.TRACKS.getOrDefault(track, track),
                TrainingService.TOPICS.entrySet().stream().filter(e -> !"IMAGING".equals(e.getKey()))
                        .filter(e -> !counts.containsKey(track + "|" + e.getKey())).map(Map.Entry::getValue).toList()))
                .filter(g -> !g.topics().isEmpty()).toList();
        return new Coverage(rows, gaps, published.size(), published.stream().filter(c -> "APPROVED".equals(c.status())).count());
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void requireTeacher(DoctorAccount d) {
        if (d == null || !Boolean.TRUE.equals(d.getEnabled()) || !TrainingService.TEACHER_ROLES.contains(d.getRoleId()))
            throw new BusinessException(403, "需要临床医生（教师）权限");
    }
}
