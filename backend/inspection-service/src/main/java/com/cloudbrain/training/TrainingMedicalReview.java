package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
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
                             String caseStatus, String status, Review latest) {}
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
                c.status(), status(l == null ? null : l.review().verdict(), l == null ? null : l.hash(), c.hash()), l == null ? null : l.review());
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
        if(entity.isCapturedVisit()) {
            if(entity.getPrivacyConfirmedAt()==null || entity.getMediaReviewConfirmedAt()==null)
                throw new BusinessException("真实采集病例须先完成人工隐私和媒体复核");
            consents.requirePublishable(entity);
        }
        db.update("INSERT INTO training_case_review(case_id,reviewer_id,reviewer_name,reviewer_title,verdict,note,content_hash) VALUES(?,?,?,?,?,?,?)",
                caseId, d.getId(), Objects.toString(d.getName(), "未记录"), d.getTitle(), verdict, note.isEmpty() ? null : note, c.hash());
        return view(c, latest().get(caseId));
    }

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
