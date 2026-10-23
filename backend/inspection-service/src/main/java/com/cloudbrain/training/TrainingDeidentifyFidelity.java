package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Finding;
import com.cloudbrain.common.training.TrainingDeidentifyContracts;
import com.cloudbrain.training.StagedContracts.*;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Deterministic clinical fact binding for the AI teaching rewrite. This is a
 * conservative textual check, not a claim that the rewrite is medically
 * equivalent; the doctor still reviews it. It prevents a global bag of values
 * from passing when the model assigns a valid value to the wrong measurement.
 */
final class TrainingDeidentifyFidelity {
    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z0-9_])[-+]?\\d+(?:\\.\\d+)?(?![A-Za-z0-9_])");
    private static final Pattern NEGATION = Pattern.compile("(?iu)(?:未见|未发现|无|否认|不伴|未提示|阴性|negative|no evidence|without)");
    private TrainingDeidentifyFidelity() {}

    record FieldDiff(String field, String status, int numericFacts, boolean unitPreserved, boolean negationPreserved) {}

    static List<FieldDiff> validate(ResultContent source, ResultKey key, TrainingDeidentifyContracts.Result output) {
        String reports = Objects.toString(output.reports(), "");
        List<FieldDiff> differences = new ArrayList<>();
        Map<Integer, String> flags = new HashMap<>();
        for (LabKey labKey : safe(key == null ? null : key.labs())) flags.put(labKey.index(), labKey.expected());
        int totalMetrics = safe(source == null ? null : source.labs()).stream().mapToInt(x -> safe(x.metrics()).size()).sum();
        int totalFindings = safe(source == null ? null : source.exams()).stream().mapToInt(x -> safe(x.findings()).size()).sum();
        int ordinal = 0;
        for (LabBlock lab : safe(source == null ? null : source.labs())) {
            for (LabMetric metric : safe(lab.metrics())) {
                String field = "LAB_METRIC_" + (++ordinal);
                String related = relatedClauses(reports, metric.name());
                if (related.isBlank() && totalMetrics == 1) related = reports;
                if (related.isBlank()) reject(field);
                // Keep value and unit in the clause belonging to this metric.
                // Multiplication notation (3.2 x 10^9/L) may be formatted
                // differently by the editor, so bind each token rather than a
                // literal concatenation.
                requirePrimaryValue(metric.value(), metric.unit(), related, field);
                String unit = normalize(metric.unit());
                if (!unit.isBlank() && !normalize(related).contains(unit)) reject(field);
                requireNumbers(metric.reference(), related, field);
                String flag = flags.get(metric.index());
                if (flag != null && !hasFlag(related, flag)) reject(field);
                differences.add(new FieldDiff(field, "PRESERVED", numberCount(metric.value()) + numberCount(metric.reference()), true, true));
            }
        }
        ordinal = 0;
        for (ExamBlock exam : safe(source == null ? null : source.exams())) {
            for (Finding finding : safe(exam.findings())) {
                String field = "EXAM_FINDING_" + (++ordinal);
                String anchor = Objects.toString(finding.structure(), "").strip();
                String related = anchor.isBlank() ? reports : relatedClauses(reports, anchor);
                if (related.isBlank() && totalFindings == 1) related = reports;
                if (related.isBlank()) reject(field);
                requireNumbers(finding.measurement(), related, field);
                // Preserve a negative finding at its anatomical anchor. A
                // negation elsewhere in the report does not satisfy it.
                if (hasNegation(finding.description()) && !hasNegation(related)) reject(field);
                differences.add(new FieldDiff(field, "PRESERVED", numberCount(finding.measurement()), true, !hasNegation(finding.description()) || hasNegation(related)));
            }
        }
        return List.copyOf(differences);
    }

    private static String relatedClauses(String output, String anchor) {
        String normalizedAnchor = normalize(anchor);
        if (normalizedAnchor.isBlank()) return "";
        StringBuilder related = new StringBuilder();
        for (String clause : output.split("[；;。\\n]")) {
            if (normalize(clause).contains(normalizedAnchor)) related.append(' ').append(clause);
        }
        return related.toString();
    }

    private static void requireNumbers(String source, String output, String field) {
        Set<String> out = numbers(output);
        if (!out.containsAll(numbers(source))) reject(field);
    }
    private static void requirePrimaryValue(String value, String unit, String output, String field) {
        String text = normalize(output);
        String v = normalize(value), u = normalize(unit);
        if (v.isBlank()) return;
        int vi = text.indexOf(v);
        int ui = u.isBlank() ? vi : text.indexOf(u, Math.max(0, vi));
        if (vi < 0 || (!u.isBlank() && ui < 0) || (ui >= 0 && ui < vi)) reject(field);
    }
    private static Set<String> numbers(String text) {
        Set<String> values = new LinkedHashSet<>(); var m = NUMBER.matcher(Objects.toString(text, ""));
        while (m.find()) values.add(m.group());
        return values;
    }
    private static int numberCount(String text) { return numbers(text).size(); }
    private static boolean hasNegation(String text) { return NEGATION.matcher(Objects.toString(text, "")).find(); }
    private static boolean hasFlag(String clause, String expected) {
        String out = Objects.toString(clause, "").toUpperCase(Locale.ROOT);
        return switch (expected.toUpperCase(Locale.ROOT)) {
            case "HIGH" -> out.matches("(?s).*(?:\\bHIGH\\b|偏高|升高|高值|↑).*");
            case "LOW" -> out.matches("(?s).*(?:\\bLOW\\b|偏低|降低|低值|↓).*");
            case "NORMAL" -> out.matches("(?s).*(?:\\bNORMAL\\b|正常|参考范围内).*");
            default -> false;
        };
    }
    private static String normalize(String text) {
        return Normalizer.normalize(Objects.toString(text, ""), Normalizer.Form.NFKC)
                .replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
    private static void reject(String field) {
        throw new BusinessException("AI 脱敏结果关键字段关系未保留：" + field);
    }
    private static <T> List<T> safe(List<T> values) { return values == null ? List.of() : values; }
}
