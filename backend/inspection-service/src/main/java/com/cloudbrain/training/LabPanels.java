package com.cloudbrain.training;

import com.cloudbrain.training.StagedContracts.LabBlock;
import com.cloudbrain.training.StagedContracts.LabKey;
import com.cloudbrain.training.StagedContracts.LabMetric;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Standard lab panels used when a visit snapshot only stored a placeholder or a single metric. */
final class LabPanels {
    private record Row(String name, String normalValue, String abnormalValue, boolean highWhenAbnormal, String unit, String reference) {}

    private LabPanels() {}

    static boolean sparse(List<LabMetric> metrics) {
        if (metrics == null || metrics.size() <= 1) return true;
        return metrics.stream().allMatch(m -> m.name() != null && m.name().contains("演示"));
    }

    static List<LabBlock> expand(List<LabBlock> blocks, String recordText, List<LabKey> keys) {
        int index = 0;
        List<LabBlock> out = new ArrayList<>();
        boolean abnormal = abnormal(recordText);
        for (LabBlock block : blocks == null ? List.<LabBlock>of() : blocks) {
            List<Row> panel = panel(block.itemName());
            if (!sparse(block.metrics()) || panel.isEmpty()) {
                List<LabMetric> kept = new ArrayList<>();
                for (LabMetric metric : block.metrics() == null ? List.<LabMetric>of() : block.metrics()) {
                    kept.add(new LabMetric(index, metric.name(), metric.value(), metric.unit(), metric.reference()));
                    keys.add(new LabKey(index, flag(metric.value(), metric.reference()), null));
                    index++;
                }
                out.add(new LabBlock(block.itemName(), kept));
                continue;
            }
            List<LabMetric> metrics = new ArrayList<>();
            for (int i = 0; i < panel.size(); i++) {
                Row row = panel.get(i);
                boolean useAbnormal = abnormal && i == 0 && row.abnormalValue() != null;
                String value = useAbnormal ? row.abnormalValue() : row.normalValue();
                metrics.add(new LabMetric(index, row.name(), value, row.unit(), row.reference()));
                keys.add(new LabKey(index, flag(value, row.reference()), useAbnormal ? "结合病历，该项偏离参考范围" : null));
                index++;
            }
            out.add(new LabBlock(block.itemName(), metrics));
        }
        return out;
    }

    private static boolean abnormal(String text) {
        String s = text == null ? "" : text;
        return s.contains("升高") || s.contains("降低") || s.contains("感染") || s.contains("发热") || s.contains("肺炎")
                || s.contains("贫血") || s.contains("糖尿病") || s.contains("血糖") || s.contains("梗死") || s.contains("出血");
    }

    private static String flag(String value, String reference) {
        Matcher range = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[-~～]\\s*(\\d+(?:\\.\\d+)?)").matcher(reference == null ? "" : reference);
        BigDecimal number = number(value);
        if (number == null || !range.find()) return "NORMAL";
        BigDecimal low = new BigDecimal(range.group(1));
        BigDecimal high = new BigDecimal(range.group(2));
        if (number.compareTo(low) < 0) return "LOW";
        if (number.compareTo(high) > 0) return "HIGH";
        return "NORMAL";
    }

    private static BigDecimal number(String value) {
        if (value == null) return null;
        Matcher matcher = Pattern.compile("-?\\d+(?:\\.\\d+)?").matcher(value);
        return matcher.find() ? new BigDecimal(matcher.group()) : null;
    }

    private static List<Row> panel(String itemName) {
        String name = itemName == null ? "" : itemName.toLowerCase(Locale.ROOT);
        if (name.contains("血常规")) return List.of(
                row("白细胞计数", "6.5", "12.8", "×10^9/L", "3.5-9.5"),
                row("红细胞计数", "4.5", "3.4", "×10^12/L", "3.8-5.1"),
                row("血红蛋白", "135", "98", "g/L", "115-150"),
                row("红细胞压积", "0.41", "0.30", "", "0.35-0.45"),
                row("血小板计数", "220", "86", "×10^9/L", "125-350"),
                row("中性粒细胞百分比", "62", "82", "%", "40-75"),
                row("淋巴细胞百分比", "28", "12", "%", "20-50"));
        if (name.contains("肝功能")) return List.of(
                row("丙氨酸氨基转移酶", "22", "86", "U/L", "7-40"),
                row("天门冬氨酸氨基转移酶", "24", "78", "U/L", "13-35"),
                row("总胆红素", "12", "38", "μmol/L", "3.4-17.1"),
                row("白蛋白", "45", "32", "g/L", "40-55"),
                row("碱性磷酸酶", "70", "160", "U/L", "45-125"));
        if (name.contains("肾功能")) return List.of(
                row("肌酐", "72", "146", "μmol/L", "41-81"),
                row("尿素", "5.2", "11.4", "mmol/L", "2.9-8.2"),
                row("尿酸", "280", "480", "μmol/L", "155-357"));
        if (name.contains("血脂")) return List.of(
                row("总胆固醇", "4.6", "6.4", "mmol/L", "0-5.2"),
                row("甘油三酯", "1.2", "2.8", "mmol/L", "0-1.7"),
                row("低密度脂蛋白", "2.6", "4.2", "mmol/L", "0-3.4"),
                row("高密度脂蛋白", "1.3", "0.8", "mmol/L", "1.0-2.0"));
        if (name.contains("血糖") && !name.contains("糖化")) return List.of(row("葡萄糖", "5.2", "9.6", "mmol/L", "3.9-6.1"));
        if (name.contains("糖化")) return List.of(row("糖化血红蛋白", "5.4", "8.2", "%", "4.0-6.0"));
        if (name.contains("心肌")) return List.of(
                row("肌酸激酶", "90", "420", "U/L", "40-200"),
                row("肌酸激酶同工酶", "12", "48", "U/L", "0-25"),
                row("肌钙蛋白", "0.01", "0.42", "ng/mL", "0-0.04"));
        if (name.contains("凝血")) return List.of(
                row("凝血酶原时间", "12.0", "16.5", "秒", "11-14.5"),
                row("部分凝血活酶时间", "30", "46", "秒", "25-37"),
                row("纤维蛋白原", "3.0", "1.4", "g/L", "2.0-4.0"),
                row("凝血酶时间", "16", "22", "秒", "14-21"));
        if (name.contains("甲状腺")) return List.of(
                row("促甲状腺激素", "2.1", "8.4", "mIU/L", "0.27-4.2"),
                row("游离三碘甲状腺原氨酸", "4.6", "8.8", "pmol/L", "3.1-6.8"),
                row("游离甲状腺素", "16", "28", "pmol/L", "12-22"));
        if (name.contains("反应蛋白")) return List.of(row("C反应蛋白", "3", "46", "mg/L", "0-10"));
        if (name.contains("降钙素原")) return List.of(row("降钙素原", "0.04", "1.2", "ng/mL", "0-0.05"));
        if (name.contains("电解质")) return List.of(
                row("血钾", "4.1", "3.1", "mmol/L", "3.5-5.3"),
                row("血钠", "140", "128", "mmol/L", "137-147"),
                row("血氯", "102", "94", "mmol/L", "99-110"));
        if (name.contains("尿常规")) return List.of(
                row("尿蛋白", "阴性", "1+", "", "阴性"),
                row("尿潜血", "阴性", "2+", "", "阴性"),
                row("尿白细胞", "阴性", "1+", "", "阴性"),
                row("比重", "1.015", "1.030", "", "1.003-1.030"));
        return List.of();
    }

    private static Row row(String name, String normal, String abnormal, String unit, String reference) {
        boolean high = new BigDecimal(number(abnormal) == null ? "0" : number(abnormal).toPlainString())
                .compareTo(new BigDecimal(number(normal) == null ? "0" : number(normal).toPlainString())) > 0;
        return new Row(name, normal, abnormal, high, unit, reference);
    }
}
