package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminOperationAuditStore;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 处方审核药品知识：药师依据药品说明书和本院处方集维护，系统不预置剂量、禁忌或相互作用。
 * 路径在 /api/admin/drugs 下，沿用「诊疗目录管理」权限；每次修改写审计，改动内容会把审核状态退回「未审核」。
 */
@RestController
@RequestMapping("/api/admin/drugs/knowledge")
public class AdminDrugKnowledgeController {

    private static final Set<String> REVIEW = Set.of("UNREVIEWED", "REVIEWED", "EXPIRED");
    private static final Set<String> SEVERITY = Set.of("HIGH", "MID", "LOW");

    private final JdbcTemplate db;
    private final CurrentAdminService currentAdminService;
    private final AdminOperationAuditStore auditStore;

    public AdminDrugKnowledgeController(JdbcTemplate db, CurrentAdminService currentAdminService, AdminOperationAuditStore auditStore) {
        this.db = db;
        this.currentAdminService = currentAdminService;
        this.auditStore = auditStore;
    }

    public record Drug(Long id, String genericName, String aliases, String drugClass, String atcCode, String nhsaCode, String doseUnit,
                       BigDecimal maxSingleDose, BigDecimal maxDailyDose, String contraindications, String pregnancyNote,
                       String lactationNote, String renalNote, String hepaticNote, String pediatricNote, String source,
                       String reviewStatus, String reviewedBy, Boolean enabled, LocalDateTime updatedAt) {}
    public record Interaction(Long id, String subjectA, String subjectB, String severity, String description, String source,
                              String reviewStatus, String reviewedBy, Boolean enabled, LocalDateTime updatedAt) {}

    private static final String DRUG_COLS = "id,generic_name,aliases,drug_class,atc_code,nhsa_code,dose_unit,max_single_dose,max_daily_dose,contraindications,"
            + "pregnancy_note,lactation_note,renal_note,hepatic_note,pediatric_note,source,review_status,reviewed_by,enabled,updated_at";

    @GetMapping
    public Result<List<Drug>> drugs(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(db.query("SELECT " + DRUG_COLS + " FROM drug_knowledge ORDER BY enabled DESC, generic_name", (r, n) -> drugRow(r)));
    }

    @PostMapping
    public Result<Drug> saveDrug(@RequestHeader("Authorization") String authorization, @RequestBody Drug input) {
        var admin = currentAdminService.requireAdmin(authorization);
        Drug d = validate(input);
        Long id = d.id();
        if (id == null) {
            db.update("INSERT INTO drug_knowledge(generic_name,aliases,drug_class,atc_code,nhsa_code,dose_unit,max_single_dose,max_daily_dose,contraindications,"
                            + "pregnancy_note,lactation_note,renal_note,hepatic_note,pediatric_note,source,review_status,reviewed_by,reviewed_at,enabled,updated_by) "
                            + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    d.genericName(), d.aliases(), d.drugClass(), d.atcCode(), d.nhsaCode(), d.doseUnit(), d.maxSingleDose(), d.maxDailyDose(),
                    d.contraindications(), d.pregnancyNote(), d.lactationNote(), d.renalNote(), d.hepaticNote(), d.pediatricNote(), d.source(),
                    d.reviewStatus(), d.reviewedBy(), "REVIEWED".equals(d.reviewStatus()) ? LocalDateTime.now() : null,
                    Boolean.FALSE.equals(d.enabled()) ? 0 : 1, admin.adminAccountId());
            id = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        } else {
            db.update("UPDATE drug_knowledge SET generic_name=?,aliases=?,drug_class=?,atc_code=?,nhsa_code=?,dose_unit=?,max_single_dose=?,max_daily_dose=?,"
                            + "contraindications=?,pregnancy_note=?,lactation_note=?,renal_note=?,hepatic_note=?,pediatric_note=?,source=?,review_status=?,reviewed_by=?,"
                            + "reviewed_at=IF(?='REVIEWED',NOW(6),NULL),enabled=?,updated_by=? WHERE id=?",
                    d.genericName(), d.aliases(), d.drugClass(), d.atcCode(), d.nhsaCode(), d.doseUnit(), d.maxSingleDose(), d.maxDailyDose(),
                    d.contraindications(), d.pregnancyNote(), d.lactationNote(), d.renalNote(), d.hepaticNote(), d.pediatricNote(), d.source(),
                    d.reviewStatus(), d.reviewedBy(), d.reviewStatus(), Boolean.FALSE.equals(d.enabled()) ? 0 : 1, admin.adminAccountId(), id);
        }
        Drug saved = db.query("SELECT " + DRUG_COLS + " FROM drug_knowledge WHERE id=?", (r, n) -> drugRow(r), id).stream().findFirst()
                .orElseThrow(() -> new BusinessException(404, "药品知识不存在"));
        auditStore.record(admin.adminAccountId(), "drug-knowledge", String.valueOf(id), input.id() == null ? "CREATE" : "UPDATE", null,
                saved.genericName() + " " + saved.reviewStatus(), saved.source());
        return Result.success(saved);
    }

    @GetMapping("/interactions")
    public Result<List<Interaction>> interactions(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(db.query("SELECT id,subject_a,subject_b,severity,description,source,review_status,reviewed_by,enabled,updated_at FROM drug_interaction "
                + "ORDER BY enabled DESC, severity, subject_a", (r, n) -> interactionRow(r)));
    }

    @PostMapping("/interactions")
    public Result<Interaction> saveInteraction(@RequestHeader("Authorization") String authorization, @RequestBody Interaction input) {
        var admin = currentAdminService.requireAdmin(authorization);
        Interaction x = validate(input);
        Long id = x.id();
        if (id == null) {
            db.update("INSERT INTO drug_interaction(subject_a,subject_b,severity,description,source,review_status,reviewed_by,reviewed_at,enabled,updated_by) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    x.subjectA(), x.subjectB(), x.severity(), x.description(), x.source(), x.reviewStatus(), x.reviewedBy(),
                    "REVIEWED".equals(x.reviewStatus()) ? LocalDateTime.now() : null, Boolean.FALSE.equals(x.enabled()) ? 0 : 1, admin.adminAccountId());
            id = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        } else {
            db.update("UPDATE drug_interaction SET subject_a=?,subject_b=?,severity=?,description=?,source=?,review_status=?,reviewed_by=?,"
                            + "reviewed_at=IF(?='REVIEWED',NOW(6),NULL),enabled=?,updated_by=? WHERE id=?",
                    x.subjectA(), x.subjectB(), x.severity(), x.description(), x.source(), x.reviewStatus(), x.reviewedBy(), x.reviewStatus(),
                    Boolean.FALSE.equals(x.enabled()) ? 0 : 1, admin.adminAccountId(), id);
        }
        Interaction saved = db.query("SELECT id,subject_a,subject_b,severity,description,source,review_status,reviewed_by,enabled,updated_at FROM drug_interaction WHERE id=?",
                (r, n) -> interactionRow(r), id).stream().findFirst().orElseThrow(() -> new BusinessException(404, "相互作用不存在"));
        auditStore.record(admin.adminAccountId(), "drug-interaction", String.valueOf(id), input.id() == null ? "CREATE" : "UPDATE", null,
                saved.subjectA() + "+" + saved.subjectB() + " " + saved.severity(), saved.source());
        return Result.success(saved);
    }

    static Drug validate(Drug d) {
        if (d == null) throw new BusinessException("请求内容为空");
        String name = req(d.genericName(), 128, "通用名");
        String source = req(d.source(), 255, "依据（药品说明书或处方集版本）");
        String unit = opt(d.doseUnit(), 16);
        if ((d.maxSingleDose() != null || d.maxDailyDose() != null) && unit == null) throw new BusinessException("填写最大剂量时必须填写剂量单位");
        if ((d.maxSingleDose() != null && d.maxSingleDose().signum() <= 0) || (d.maxDailyDose() != null && d.maxDailyDose().signum() <= 0))
            throw new BusinessException("最大剂量须为正数");
        if (d.maxSingleDose() != null && d.maxDailyDose() != null && d.maxSingleDose().compareTo(d.maxDailyDose()) > 0)
            throw new BusinessException("单次最大剂量不能大于每日最大剂量");
        String review = review(d.reviewStatus(), d.reviewedBy());
        return new Drug(d.id(), name, opt(d.aliases(), 512), opt(d.drugClass(), 64), opt(d.atcCode(), 16), opt(d.nhsaCode(), 32), unit,
                d.maxSingleDose(), d.maxDailyDose(), opt(d.contraindications(), 4000), opt(d.pregnancyNote(), 500), opt(d.lactationNote(), 500),
                opt(d.renalNote(), 500), opt(d.hepaticNote(), 500), opt(d.pediatricNote(), 500), source, review, opt(d.reviewedBy(), 64), d.enabled(), null);
    }

    static Interaction validate(Interaction x) {
        if (x == null) throw new BusinessException("请求内容为空");
        String a = req(x.subjectA(), 128, "药品或类别 A"), b = req(x.subjectB(), 128, "药品或类别 B");
        if (a.equals(b)) throw new BusinessException("相互作用的两方不能相同");
        String severity = x.severity() == null ? "" : x.severity().strip().toUpperCase();
        if (!SEVERITY.contains(severity)) throw new BusinessException("严重程度只能是 HIGH、MID 或 LOW");
        return new Interaction(x.id(), a, b, severity, req(x.description(), 500, "说明"), req(x.source(), 255, "依据"),
                review(x.reviewStatus(), x.reviewedBy()), opt(x.reviewedBy(), 64), x.enabled(), null);
    }

    /** A REVIEWED entry must name the reviewing pharmacist. */
    private static String review(String status, String reviewedBy) {
        String s = status == null || status.isBlank() ? "UNREVIEWED" : status.strip().toUpperCase();
        if (!REVIEW.contains(s)) throw new BusinessException("审核状态无效");
        if ("REVIEWED".equals(s) && (reviewedBy == null || reviewedBy.isBlank())) throw new BusinessException("标为已审核时请填写审核药师");
        return s;
    }
    private static String req(String v, int max, String label) {
        String s = v == null ? "" : v.strip();
        if (s.isEmpty() || s.length() > max) throw new BusinessException("请填写" + label + "，最多" + max + "字");
        return s;
    }
    private static String opt(String v, int max) {
        if (v == null || v.isBlank()) return null;
        String s = v.strip();
        if (s.length() > max) throw new BusinessException("内容过长，最多" + max + "字");
        return s;
    }
    private static Drug drugRow(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Drug(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7),
                r.getBigDecimal(8), r.getBigDecimal(9), r.getString(10), r.getString(11), r.getString(12), r.getString(13), r.getString(14),
                r.getString(15), r.getString(16), r.getString(17), r.getString(18), r.getBoolean(19), r.getTimestamp(20).toLocalDateTime());
    }
    private static Interaction interactionRow(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Interaction(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7),
                r.getString(8), r.getBoolean(9), r.getTimestamp(10).toLocalDateTime());
    }
}
