package com.cloudbrain.clinicalai.service;

import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.service.ClinicalRuleMatchService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class MockClinicalResultInterpretationService {

    private final ClinicalRuleMatchService ruleMatchService;

    public MockClinicalResultInterpretationService(ClinicalRuleMatchService ruleMatchService) {
        this.ruleMatchService = ruleMatchService;
    }

    /** The rule-based text and the indicator rules it was taken from (empty for the generic wording). */
    public record Interpretation(String text, List<ClinicalIndicatorRule> rules) {}

    public String generate(ClinicalResultContext context) {
        return interpret(context).text();
    }

    public Interpretation interpret(ClinicalResultContext context) {
        String text = join(context.itemName(), context.itemCategory(), context.resultSummary(),
                context.abnormalFlags(), context.doctorInterpretation());
        String prefix = attachmentPrefix(context);
        List<ClinicalIndicatorRule> matchedRules = ruleMatchService.matchIndicatorRules(
                normalizeResultType(context.resultType()), context.itemName(), text);
        if (!matchedRules.isEmpty()) {
            ClinicalIndicatorRule rule = matchedRules.get(0);
            return new Interpretation(prefix + join(rule.getExplanation(), rule.getSuggestion(), "本解释仅供辅助理解，请以医生最终解读为准。"), List.of(rule));
        }
        return new Interpretation(generic(context, text, prefix), List.of());
    }

    private String generic(ClinicalResultContext context, String text, String prefix) {

        String lower = text.toLowerCase(Locale.ROOT);
        boolean normal = containsAny(text, "未见明显异常", "无明显异常", "正常", "阴性");

        if (normal) {
            return prefix + "本次" + resultType(context) + "未提示明显异常，建议结合患者当前症状和医生体格检查综合判断。如症状持续、加重或出现新的不适，应按医嘱复诊或进一步完善相关检查。";
        }
        if (containsAny(text, "胸部", "CT", "肺", "呼吸") || lower.contains("ct")) {
            return prefix + "本次检查提示胸部或呼吸系统相关信息需要结合临床症状判断。若存在胸闷、气短、咳嗽、发热等表现，建议按医生意见随访或进一步专科评估。";
        }
        if (containsAny(text, "心电", "心率", "心律", "ST") || lower.contains("st")) {
            return prefix + "本次检查涉及心电或心血管相关指标，建议结合胸闷、心悸、胸痛等症状以及既往病史综合判断。若症状明显或反复出现，应及时心内科复诊。";
        }
        if (containsAny(text, "白细胞") || lower.contains("wbc") || lower.contains("infection")) {
            return prefix + "检验结果提示白细胞或感染相关指标异常，可能与感染、炎症或应激状态有关。建议结合体温、症状变化和医生查体判断，必要时复查或调整治疗方案。";
        }
        if (containsAny(text, "肝功能", "谷丙", "谷草", "胆红素") || lower.contains("alt") || lower.contains("ast")) {
            return prefix + "检验结果涉及肝功能指标，建议关注近期用药、饮酒、感染及基础肝病等因素。请结合医生解读决定是否复查肝功能或进一步评估。";
        }
        if (containsAny(text, "肾功能", "肌酐", "尿素", "尿酸") || lower.contains("cr") || lower.contains("bun")) {
            return prefix + "检验结果涉及肾功能相关指标，建议结合饮水、用药、基础疾病和既往结果趋势判断。若指标持续异常，应按医嘱复查或进一步肾内科评估。";
        }
        if (containsAny(text, "血糖", "葡萄糖") || lower.contains("glucose")) {
            return prefix + "检验结果涉及血糖水平，需要结合空腹或餐后状态、近期饮食和既往糖代谢情况综合判断。若反复异常，建议进一步完善糖化血红蛋白等评估。";
        }
        return prefix + "本次" + resultType(context) + "结果需要结合患者症状、既往病史和医生判断综合分析。AI 解读仅用于辅助理解结果含义，具体诊疗方案请以医生意见为准。";
    }

    private String attachmentPrefix(ClinicalResultContext context) {
        int count = context.attachmentCount();
        if (count == 0) {
            return "";
        }
        String typeHint = "";
        if (context.examType() != null && !context.examType().isBlank()) {
            typeHint = "（" + context.examType().trim().toUpperCase(Locale.ROOT) + " 影像）";
        }
        return "已收到医生上传的 " + count + " 张检查影像" + typeHint + "。";
    }

    private String normalizeResultType(String resultType) {
        if (resultType == null || resultType.isBlank()) {
            return "";
        }
        String upper = resultType.toUpperCase(Locale.ROOT);
        if (upper.contains("LAB") || resultType.contains("检验")) {
            return "LAB";
        }
        if (upper.contains("EXAM") || resultType.contains("检查")) {
            return "EXAM";
        }
        return upper;
    }

    private String resultType(ClinicalResultContext context) {
        return context.resultType() == null || context.resultType().isBlank() ? "检查/检验" : context.resultType();
    }

    private boolean containsAny(String text, String... keywords) {
        if (text == null) {
            return false;
        }
        for (String keyword : keywords) {
            if (keyword != null && !keyword.isBlank() && text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String join(String... values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                if (!builder.isEmpty()) {
                    builder.append(' ');
                }
                builder.append(value);
            }
        }
        return builder.toString();
    }
}
