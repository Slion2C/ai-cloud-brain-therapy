package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminOperationAuditStore;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.lab.LabProfile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 检验危急值规则。阈值由检验科依据本院危急值制度录入，系统不预置、不由 AI 生成；每次修改都写审计。
 * 路径在 /api/admin/lab-items 下，沿用「诊疗目录管理」权限。
 */
@RestController
@RequestMapping("/api/admin/lab-items/critical-rules")
public class AdminLabCriticalRuleController {

    private static final String MODULE = "lab-critical-rule";

    private final JdbcTemplate db;
    private final CurrentAdminService currentAdminService;
    private final AdminOperationAuditStore auditStore;

    public AdminLabCriticalRuleController(JdbcTemplate db, CurrentAdminService currentAdminService, AdminOperationAuditStore auditStore) {
        this.db = db;
        this.currentAdminService = currentAdminService;
        this.auditStore = auditStore;
    }

    public record Rule(Long id, String profileCode, String indicatorCode, String indicatorName, String unit,
                       BigDecimal criticalLow, BigDecimal criticalHigh, Integer ageMin, Integer ageMax, String gender,
                       String basis, Boolean enabled, LocalDateTime updatedAt) {}

    @GetMapping
    public Result<List<Rule>> list(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(db.query("SELECT id,profile_code,indicator_code,indicator_name,unit,critical_low,critical_high,age_min,age_max,gender,basis,enabled,updated_at "
                        + "FROM lab_critical_rule ORDER BY enabled DESC, profile_code, indicator_code, indicator_name, id",
                (r, n) -> new Rule(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getBigDecimal(6), r.getBigDecimal(7),
                        (Integer) r.getObject(8), (Integer) r.getObject(9), r.getString(10), r.getString(11), r.getBoolean(12),
                        r.getTimestamp(13).toLocalDateTime())));
    }

    @PostMapping
    public Result<Rule> save(@RequestHeader("Authorization") String authorization, @RequestBody Rule input) {
        var admin = currentAdminService.requireAdmin(authorization);
        Rule r = validate(input);
        Long id = r.id();
        String before = null;
        if (id == null) {
            db.update("INSERT INTO lab_critical_rule(profile_code,indicator_code,indicator_name,unit,critical_low,critical_high,age_min,age_max,gender,basis,enabled,updated_by) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                    r.profileCode(), r.indicatorCode(), r.indicatorName(), r.unit(), r.criticalLow(), r.criticalHigh(), r.ageMin(), r.ageMax(), r.gender(),
                    r.basis(), Boolean.FALSE.equals(r.enabled()) ? 0 : 1, admin.adminAccountId());
            id = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        } else {
            before = describe(find(id));
            db.update("UPDATE lab_critical_rule SET profile_code=?,indicator_code=?,indicator_name=?,unit=?,critical_low=?,critical_high=?,age_min=?,age_max=?,gender=?,basis=?,enabled=?,updated_by=? WHERE id=?",
                    r.profileCode(), r.indicatorCode(), r.indicatorName(), r.unit(), r.criticalLow(), r.criticalHigh(), r.ageMin(), r.ageMax(), r.gender(),
                    r.basis(), Boolean.FALSE.equals(r.enabled()) ? 0 : 1, admin.adminAccountId(), id);
        }
        Rule saved = find(id);
        auditStore.record(admin.adminAccountId(), MODULE, String.valueOf(id), input.id() == null ? "CREATE" : "UPDATE", before, describe(saved), saved.basis());
        return Result.success(saved);
    }

    private Rule find(Long id) {
        return db.query("SELECT id,profile_code,indicator_code,indicator_name,unit,critical_low,critical_high,age_min,age_max,gender,basis,enabled,updated_at FROM lab_critical_rule WHERE id=?",
                (r, n) -> new Rule(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getBigDecimal(6), r.getBigDecimal(7),
                        (Integer) r.getObject(8), (Integer) r.getObject(9), r.getString(10), r.getString(11), r.getBoolean(12),
                        r.getTimestamp(13).toLocalDateTime()), id).stream().findFirst()
                .orElseThrow(() -> new BusinessException(404, "危急值规则不存在"));
    }

    static Rule validate(Rule r) {
        if (r == null) throw new BusinessException("请求内容为空");
        String profile = blankToNull(r.profileCode());
        if (profile != null) LabProfile.require(profile);
        String code = blankToNull(r.indicatorCode()), name = blankToNull(r.indicatorName());
        if (code == null && name == null) throw new BusinessException("请填写标准指标编码或指标名称");
        if (code != null && profile != null && !LabProfile.require(profile).contains(code)) throw new BusinessException("标准指标不属于所选检验类型");
        String unit = blankToNull(r.unit());
        if (unit == null || unit.length() > 32) throw new BusinessException("请填写单位（结果单位不同不会换算比对）");
        if (r.criticalLow() == null && r.criticalHigh() == null) throw new BusinessException("请至少填写危急值下限或上限");
        if (r.criticalLow() != null && r.criticalHigh() != null && r.criticalLow().compareTo(r.criticalHigh()) >= 0)
            throw new BusinessException("危急值下限必须小于上限");
        if ((r.ageMin() != null && r.ageMin() < 0) || (r.ageMax() != null && r.ageMax() > 150)
                || (r.ageMin() != null && r.ageMax() != null && r.ageMin() > r.ageMax())) throw new BusinessException("适用年龄范围无效");
        String gender = blankToNull(r.gender());
        if (gender != null && !Set.of("男", "女").contains(gender)) throw new BusinessException("适用性别只能是男、女或不限");
        String basis = blankToNull(r.basis());
        if (basis == null || basis.length() > 255) throw new BusinessException("请填写制度依据（如本院危急值管理制度及版本），最多255字");
        if ((name != null && name.length() > 100) || (code != null && code.length() > 32)) throw new BusinessException("指标编码或名称过长");
        return new Rule(r.id(), profile, code, name, unit, r.criticalLow(), r.criticalHigh(), r.ageMin(), r.ageMax(), gender, basis, r.enabled(), null);
    }

    private static String describe(Rule r) {
        return (r.indicatorCode() == null ? r.indicatorName() : r.indicatorCode()) + " " + r.unit()
                + " ≤" + (r.criticalLow() == null ? "-" : r.criticalLow().stripTrailingZeros().toPlainString())
                + " ≥" + (r.criticalHigh() == null ? "-" : r.criticalHigh().stripTrailingZeros().toPlainString())
                + (Boolean.TRUE.equals(r.enabled()) ? " 启用" : " 停用");
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.strip();
    }
}
