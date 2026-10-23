package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminOperationAuditStore;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 诊断编码字典导入。只接受管理员上传的官方发布文件（如国家卫健委 ICD-10 国家临床版 2.0 的 CSV 导出），
 * 系统不预置任何编码；导入按「编码,名称」两列读取，同一编码再次导入时更新名称。
 */
@RestController
@RequestMapping("/api/admin/system-config/diagnosis-codes")
public class AdminDiagnosisCodeController {

    /** ICD-10 style codes: a letter, two digits, optional dot and extension (e.g. J18.900, I10.x00x002). */
    static final Pattern ICD10 = Pattern.compile("[A-Z][0-9]{2}(\\.[0-9A-Za-z]{1,8})?(\\+[A-Z][0-9]{2}(\\.[0-9A-Za-z]{1,8})?)?");
    static final Set<String> SYSTEMS = Set.of("ICD10_CN_CLINICAL_2.0", "ICD10_CN_CLINICAL_1.1");
    private static final int MAX_ROWS = 60_000;

    private final JdbcTemplate db;
    private final CurrentAdminService currentAdminService;
    private final AdminOperationAuditStore auditStore;

    public AdminDiagnosisCodeController(JdbcTemplate db, CurrentAdminService currentAdminService, AdminOperationAuditStore auditStore) {
        this.db = db;
        this.currentAdminService = currentAdminService;
        this.auditStore = auditStore;
    }

    public record Summary(String codeSystem, long count, String sourceFile, LocalDateTime importedAt) {}
    public record Row(String code, String name) {}
    public record Parsed(List<Row> rows, List<String> errors) {}

    @GetMapping
    public Result<List<Summary>> summary(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(db.query("SELECT c.code_system, COUNT(*), b.source_file, b.imported_at FROM diagnosis_code c "
                        + "LEFT JOIN code_import_batch b ON b.id = (SELECT id FROM code_import_batch WHERE code_system=c.code_system ORDER BY imported_at DESC LIMIT 1) "
                        + "WHERE c.enabled=1 GROUP BY c.code_system, b.source_file, b.imported_at",
                (r, n) -> new Summary(r.getString(1), r.getLong(2), r.getString(3), r.getTimestamp(4) == null ? null : r.getTimestamp(4).toLocalDateTime())));
    }

    @PostMapping("/import")
    @Transactional
    public Result<Summary> importFile(@RequestHeader("Authorization") String authorization,
                                      @RequestParam("codeSystem") String codeSystem,
                                      @RequestParam("sourceFile") String sourceFile,
                                      @RequestParam("file") MultipartFile file) throws IOException {
        var admin = currentAdminService.requireAdmin(authorization);
        if (!SYSTEMS.contains(codeSystem)) throw new BusinessException("编码体系只能是 " + String.join("、", SYSTEMS));
        if (sourceFile == null || sourceFile.isBlank() || sourceFile.length() > 255) throw new BusinessException("请填写官方文件名称与版本");
        if (file == null || file.isEmpty() || file.getSize() > 20L * 1024 * 1024) throw new BusinessException("请上传 20MB 以内的 CSV 文件");
        Parsed parsed = parse(file.getBytes());
        if (!parsed.errors().isEmpty()) throw new BusinessException("文件有 " + parsed.errors().size() + " 处问题，未导入：" + String.join("；", parsed.errors().subList(0, Math.min(5, parsed.errors().size()))));
        if (parsed.rows().isEmpty()) throw new BusinessException("文件中没有可导入的编码行");
        String batch = codeSystem + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        db.batchUpdate("INSERT INTO diagnosis_code(code_system,code,name,enabled,import_batch) VALUES(?,?,?,1,?) "
                        + "ON DUPLICATE KEY UPDATE name=VALUES(name), enabled=1, import_batch=VALUES(import_batch)",
                parsed.rows().stream().map(r -> new Object[]{codeSystem, r.code(), r.name(), batch}).toList());
        db.update("INSERT INTO code_import_batch(id,code_system,source_file,row_count,imported_by) VALUES(?,?,?,?,?)",
                batch, codeSystem, sourceFile.strip(), parsed.rows().size(), admin.adminAccountId());
        auditStore.record(admin.adminAccountId(), "diagnosis-code", batch, "IMPORT", null, parsed.rows().size() + " 条", sourceFile.strip());
        return Result.success(new Summary(codeSystem, parsed.rows().size(), sourceFile.strip(), LocalDateTime.now()));
    }

    /**
     * Reads "code,name" rows (UTF-8 with or without BOM, or GBK). A header row and blank lines are skipped. Every bad
     * row is reported and nothing is imported, so a half-valid file never lands in the dictionary.
     */
    static Parsed parse(byte[] bytes) throws IOException {
        Charset cs = utf8(bytes) ? StandardCharsets.UTF_8 : Charset.forName("GBK");
        List<Row> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new java.io.ByteArrayInputStream(bytes), cs))) {
            String line;
            int no = 0;
            while ((line = in.readLine()) != null) {
                no++;
                if (no == 1 && line.startsWith("﻿")) line = line.substring(1);
                if (line.isBlank()) continue;
                String[] f = line.split("[,\t]", 2);
                String code = f[0].strip().replace("\"", ""), name = f.length > 1 ? f[1].strip().replace("\"", "") : "";
                if (no == 1 && !ICD10.matcher(code).matches()) continue;   // header
                if (!ICD10.matcher(code).matches()) { errors.add("第" + no + "行编码格式无效：" + code); continue; }
                if (name.isEmpty() || name.length() > 255) { errors.add("第" + no + "行名称为空或过长"); continue; }
                if (!seen.add(code)) { errors.add("第" + no + "行编码重复：" + code); continue; }
                rows.add(new Row(code, name));
                if (rows.size() > MAX_ROWS) { errors.add("超过 " + MAX_ROWS + " 行，请分文件导入"); break; }
            }
        }
        return new Parsed(rows, errors);
    }

    private static boolean utf8(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes));
            return true;
        } catch (java.nio.charset.CharacterCodingException e) {
            return false;
        }
    }
}
