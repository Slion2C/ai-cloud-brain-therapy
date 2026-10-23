package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prescription checks against the pharmacist-maintained drug knowledge (V57). Nothing here is preset: with empty
 * tables no finding is produced, and the review says the knowledge base is not configured.
 */
@Component
public class DrugKnowledgeRules {
    public record Drug(long id, String genericName, List<String> names, String drugClass, String doseUnit,
                       BigDecimal maxSingle, BigDecimal maxDaily, List<String> contraindications,
                       String pregnancyNote, String renalNote, String hepaticNote, String source, String reviewStatus) {}
    public record Interaction(long id, String a, String b, String severity, String description, String source, String reviewStatus) {}
    /** One rule finding; level is high / mid / low as in the review response. */
    public record Finding(String level, String message, String source, String reviewStatus) {}
    public record Result(List<Finding> findings, List<String> unknownDrugs, int knownDrugs, boolean configured) {}

    private final JdbcTemplate db;

    public DrugKnowledgeRules(JdbcTemplate db) {
        this.db = db;
    }

    public List<Drug> drugs() {
        return db.query("SELECT id,generic_name,aliases,drug_class,dose_unit,max_single_dose,max_daily_dose,contraindications,pregnancy_note,renal_note,hepatic_note,source,review_status "
                        + "FROM drug_knowledge WHERE enabled=1",
                (r, n) -> {
                    List<String> names = new ArrayList<>(List.of(r.getString(2)));
                    names.addAll(split(r.getString(3), "[,，、]"));
                    return new Drug(r.getLong(1), r.getString(2), names, r.getString(4), r.getString(5), r.getBigDecimal(6), r.getBigDecimal(7),
                            split(r.getString(8), "[;；\\n]"), r.getString(9), r.getString(10), r.getString(11), r.getString(12), r.getString(13));
                });
    }

    public List<Interaction> interactions() {
        return db.query("SELECT id,subject_a,subject_b,severity,description,source,review_status FROM drug_interaction WHERE enabled=1",
                (r, n) -> new Interaction(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7)));
    }

    public Result check(InternalAiPrescriptionCheckRequest request) {
        return check(drugs(), interactions(), request);
    }

    /** Pure rule evaluation, kept static so it can be tested without a database. */
    static Result check(List<Drug> drugs, List<Interaction> interactions, InternalAiPrescriptionCheckRequest request) {
        List<Finding> out = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        List<InternalAiPrescriptionCheckRequest.Item> items = request.items() == null ? List.of() : request.items();
        Map<InternalAiPrescriptionCheckRequest.Item, Drug> matched = new LinkedHashMap<>();
        for (var item : items) {
            if (item == null || item.drugName() == null || item.drugName().isBlank()) continue;
            Drug d = find(drugs, item.drugName());
            if (d == null) unknown.add(item.drugName().strip());
            else matched.put(item, d);
        }
        String context = text(request.diagnosis()) + " " + text(request.allergyHistory());
        String allergy = text(request.allergyHistory());
        for (var e : matched.entrySet()) {
            Drug d = e.getValue();
            String label = "「" + e.getKey().drugName().strip() + "」";
            // Allergy by class: a penicillin allergy also covers amoxicillin when both are recorded as 青霉素类.
            // "青霉素类" also matches an allergy written as "青霉素过敏"; only a trailing 类 is dropped.
            String classKey = d.drugClass() == null ? "" : d.drugClass().strip().replaceAll("类$", "");
            if (!allergy.isBlank() && !classKey.isEmpty() && allergy.contains(classKey) && !negated(allergy, classKey)) {
                out.add(new Finding("high", label + "属于" + d.drugClass() + "，患者过敏史含该类药物", d.source(), d.reviewStatus()));
            }
            for (String c : d.contraindications()) {
                if (!c.isBlank() && context.contains(c) && !negated(context, c))
                    out.add(new Finding("high", label + "禁忌：" + c + "（诊断或过敏史中出现）", d.source(), d.reviewStatus()));
            }
            dose(e.getKey(), d, label, out);
        }
        List<Drug> present = new ArrayList<>(new LinkedHashSet<>(matched.values()));
        for (Interaction x : interactions) {
            for (int i = 0; i < present.size(); i++) for (int j = 0; j < present.size(); j++) {
                if (i == j) continue;
                Drug p = present.get(i), q = present.get(j);
                if (covers(x.a(), p) && covers(x.b(), q) && (i < j || !covers(x.a(), q) || !covers(x.b(), p))) {
                    out.add(new Finding(level(x.severity()), p.genericName() + " 与 " + q.genericName() + "：" + x.description(), x.source(), x.reviewStatus()));
                }
            }
        }
        return new Result(dedupe(out), unknown, matched.size(), !drugs.isEmpty());
    }

    /** Dose checks only when the prescription states a number in the rule's unit and a "每日N次" frequency. */
    private static void dose(InternalAiPrescriptionCheckRequest.Item item, Drug d, String label, List<Finding> out) {
        if (d.doseUnit() == null || d.doseUnit().isBlank()) return;
        BigDecimal single = amount(item.dosage(), d.doseUnit());
        if (single == null) return;
        if (d.maxSingle() != null && single.compareTo(d.maxSingle()) > 0)
            out.add(new Finding("high", label + "单次剂量 " + plain(single) + d.doseUnit() + " 超过上限 " + plain(d.maxSingle()) + d.doseUnit(), d.source(), d.reviewStatus()));
        Integer times = timesPerDay(item.frequency());
        if (d.maxDaily() != null && times != null) {
            BigDecimal daily = single.multiply(BigDecimal.valueOf(times));
            if (daily.compareTo(d.maxDaily()) > 0)
                out.add(new Finding("high", label + "每日剂量 " + plain(daily) + d.doseUnit() + " 超过上限 " + plain(d.maxDaily()) + d.doseUnit(), d.source(), d.reviewStatus()));
        }
    }

    private static final Pattern AMOUNT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(mg|g|μg|ug|ml|mL|IU|U|万U)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIMES = Pattern.compile("每日\\s*(\\d+)\\s*次|一日\\s*(\\d+)\\s*次|(?i)\\b(qd|bid|tid|qid)\\b");

    static BigDecimal amount(String dosage, String unit) {
        if (dosage == null) return null;
        Matcher m = AMOUNT.matcher(dosage);
        if (!m.find() || !m.group(2).equalsIgnoreCase(unit.replace("ug", "μg"))
                && !(m.group(2).equalsIgnoreCase("ug") && unit.equalsIgnoreCase("μg"))) return null;
        return new BigDecimal(m.group(1));
    }
    static Integer timesPerDay(String frequency) {
        if (frequency == null) return null;
        Matcher m = TIMES.matcher(frequency);
        if (!m.find()) return null;
        if (m.group(1) != null) return Integer.valueOf(m.group(1));
        if (m.group(2) != null) return Integer.valueOf(m.group(2));
        return switch (m.group(3).toLowerCase(Locale.ROOT)) { case "qd" -> 1; case "bid" -> 2; case "tid" -> 3; default -> 4; };
    }

    private static Drug find(List<Drug> drugs, String prescribed) {
        String p = prescribed.strip();
        Drug best = null;
        int bestLen = 0;
        for (Drug d : drugs) for (String n : d.names()) {
            if (!n.isBlank() && p.contains(n) && n.length() > bestLen) { best = d; bestLen = n.length(); }
        }
        return best;
    }
    private static boolean covers(String subject, Drug d) {
        String s = text(subject);
        return !s.isBlank() && (s.equals(d.genericName()) || s.equals(text(d.drugClass())) || d.names().contains(s));
    }
    private static boolean negated(String text, String word) {
        int at = text.indexOf(word);
        if (at < 0) return false;
        String before = text.substring(Math.max(0, at - 4), at);
        return before.contains("无") || before.contains("否认") || before.contains("没有") || before.contains("未");
    }
    private static String level(String severity) {
        return switch (text(severity).toUpperCase(Locale.ROOT)) { case "HIGH" -> "high"; case "MID" -> "mid"; default -> "low"; };
    }
    private static List<Finding> dedupe(List<Finding> in) {
        Map<String, Finding> seen = new LinkedHashMap<>();
        for (Finding f : in) seen.putIfAbsent(f.message(), f);
        return List.copyOf(seen.values());
    }
    private static List<String> split(String v, String sep) {
        if (v == null || v.isBlank()) return List.of();
        return Arrays.stream(v.split(sep)).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
    private static String text(String v) { return v == null ? "" : v.strip(); }
    private static String plain(BigDecimal v) { return v.stripTrailingZeros().toPlainString(); }
}
