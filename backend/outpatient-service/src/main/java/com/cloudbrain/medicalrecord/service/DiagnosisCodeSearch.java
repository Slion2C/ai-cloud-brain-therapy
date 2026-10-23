package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/** Lookup in the diagnosis code dictionary (V58), which only holds codes imported from the official file. */
@Component
public class DiagnosisCodeSearch {
    public record Code(String codeSystem, String code, String name) {}

    private final JdbcTemplate db;

    public DiagnosisCodeSearch(JdbcTemplate db) {
        this.db = db;
    }

    /** Matches the start of the code or any part of the name; at most 20 rows, shortest codes first. */
    public List<Code> search(String q) {
        String term = q == null ? "" : q.strip();
        if (term.isEmpty() || term.length() > 50) return List.of();
        String like = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return db.query("SELECT code_system, code, name FROM diagnosis_code WHERE enabled=1 AND (code LIKE ? OR name LIKE ?) "
                        + "ORDER BY CHAR_LENGTH(code), code LIMIT 20",
                (r, n) -> new Code(r.getString(1), r.getString(2), r.getString(3)), like.toUpperCase() + "%", "%" + like + "%");
    }

    /** A chosen code must exist in the dictionary; returns null when no code was chosen. */
    public Code require(String codeSystem, String code) {
        if (code == null || code.isBlank()) return null;
        return db.query("SELECT code_system, code, name FROM diagnosis_code WHERE enabled=1 AND code_system=? AND code=?",
                        (r, n) -> new Code(r.getString(1), r.getString(2), r.getString(3)), codeSystem, code.strip())
                .stream().findFirst().orElseThrow(() -> new BusinessException(400, "诊断编码不在已导入的编码字典中：" + code.strip()));
    }
}
