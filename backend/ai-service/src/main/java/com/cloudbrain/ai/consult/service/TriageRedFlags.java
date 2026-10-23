package com.cloudbrain.ai.consult.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Code-side red flags for patient triage. The model is also told to escalate red flags, but a model can miss one, so
 * the patient's own words are checked here first and a hit ends the triage as high risk with an emergency message,
 * whatever the model would have said. Keywords follow common emergency warning signs (chest pain, stroke signs,
 * airway and breathing, consciousness, heavy bleeding, self-harm, poisoning, pregnancy bleeding). The list is
 * deliberately broad: a false alarm costs a phone call, a miss can cost a life. Clinical staff should review it.
 */
public final class TriageRedFlags {
    private TriageRedFlags() {}

    /** One matched warning sign; department is a whitelist name or null when no department fits. */
    public record Hit(String code, String sign, String reason, String department, boolean crisis) {}

    private record Rule(String code, String reason, String department, boolean crisis, List<String> any, List<String> with) {
        Rule(String code, String reason, String department, List<String> any) { this(code, reason, department, false, any, List.of()); }
    }

    private static final List<Rule> RULES = List.of(
            new Rule("CHEST", "可能是急性心肌梗死、主动脉夹层等急症", "心内科",
                    List.of("剧烈胸痛", "胸痛难忍", "压榨样胸痛", "压榨性胸痛", "胸口压着", "胸口像压了石头", "濒死感")),
            new Rule("CHEST_PLUS", "胸痛伴出汗或向肩背放射，可能是急性心血管事件", "心内科", false,
                    List.of("胸痛", "胸口痛", "心口痛"), List.of("大汗", "出冷汗", "冷汗", "放射", "左肩", "左臂", "后背痛", "下巴痛")),
            new Rule("STROKE", "可能是脑卒中，越早到医院越好", "神经内科",
                    List.of("口角歪斜", "嘴歪", "一侧肢体无力", "一侧手脚无力", "半边身子没力", "半身不遂", "偏瘫", "说话不清", "言语不清",
                            "口齿不清", "说不出话", "突然看不清", "突然失明", "一侧脸麻", "单侧肢体麻木")),
            new Rule("BREATH", "呼吸困难可能危及生命", "呼吸内科",
                    List.of("呼吸困难", "喘不上气", "喘不过气", "憋气", "憋得慌", "透不过气", "嘴唇发紫", "口唇发紫", "口唇发绀", "窒息")),
            new Rule("CONSCIOUS", "意识改变或抽搐需要立即急诊评估", "神经内科",
                    List.of("昏迷", "意识不清", "叫不醒", "晕倒", "晕厥", "昏倒", "不省人事", "抽搐", "抽风")),
            new Rule("BLEED", "大量出血可能导致休克", null,
                    List.of("呕血", "吐血", "大量咯血", "咯血不止", "大出血", "血流不止", "止不住血", "大量便血", "黑便")),
            new Rule("HEADACHE", "突发剧烈头痛可能是脑出血等急症", "神经内科",
                    List.of("剧烈头痛", "头痛剧烈", "头痛欲裂", "炸裂样头痛", "这辈子最痛的头痛", "最严重的头痛")),
            new Rule("HEADACHE_PLUS", "头痛伴喷射样呕吐或脖子发硬，可能是颅内急症", "神经内科", false,
                    List.of("头痛", "头疼"), List.of("喷射", "脖子僵", "脖子发硬", "颈部僵硬", "颈项强直")),
            new Rule("ABDOMEN", "剧烈腹痛可能是急腹症", "消化内科",
                    List.of("剧烈腹痛", "腹痛难忍", "肚子痛得受不了", "肚子疼得受不了", "肚子硬得像板", "腹部板硬")),
            new Rule("ANAPHYLAXIS", "可能是严重过敏反应", null,
                    List.of("喉头发紧", "喉咙发紧", "喉咙肿", "嗓子肿得", "过敏性休克", "舌头肿", "全身起疹子喘")),
            new Rule("POISON", "可能是中毒或药物过量", null,
                    List.of("误服", "喝了农药", "农药中毒", "煤气中毒", "一氧化碳中毒", "吃了很多药", "过量服药", "吞了一瓶")),
            new Rule("PREGNANCY", "孕期出血或腹痛需要尽快到产科急诊", null, false,
                    List.of("怀孕", "孕期", "孕妇", "怀着孩子", "怀孕了"), List.of("出血", "流血", "见红", "腹痛", "肚子痛", "肚子疼")),
            new Rule("TRAUMA", "严重外伤需要立即急诊处理", null,
                    List.of("车祸", "高处坠落", "从高处摔下", "被刀砍", "被刺伤", "骨头露出来", "头部撞击后呕吐")),
            new Rule("SELF_HARM", "有自伤或轻生的念头", null, true,
                    List.of("想死", "不想活", "活着没意思", "自杀", "轻生", "割腕", "结束生命", "跳楼", "寻死"), List.of())
    );
    /** 40 °C and above, written as "40度", "40.5℃", "四十度". */
    private static final Pattern HIGH_FEVER = Pattern.compile("(4[0-3](\\.\\d)?|四十)\\s*(度|℃|°C|°)");
    // No "." here: it is the decimal point in "40.5℃".
    private static final Pattern CLAUSE = Pattern.compile("[，。,；;！!？?\\n]");
    /** Word negations cover a short list after them ("否认呕血、黑便"); a contrast word ends their reach. */
    private static final List<String> WORD_NEGATIONS = List.of("没有", "否认", "不是", "并没", "从未", "未见");
    private static final List<String> CONTRASTS = List.of("但", "可是", "然后", "后来", "现在");
    /** Single characters only negate the keyword right after them ("无抽搐"), not "全身无力后晕倒". */
    private static final List<String> CHAR_NEGATIONS = List.of("没", "无", "不", "未");

    /** All red flags in the text, at most one per rule, most urgent first (self-harm first because the advice differs). */
    public static List<Hit> scan(String text) {
        List<Hit> hits = new ArrayList<>();
        if (text == null || text.isBlank()) return hits;
        String[] clauses = CLAUSE.split(text.replace(" ", ""));
        for (Rule r : RULES) {
            for (String clause : clauses) {
                String sign = firstAffirmed(clause, r.any());
                if (sign == null) continue;
                // A paired rule needs the second sign anywhere in the patient's text, not negated.
                if (!r.with().isEmpty() && !anyAffirmed(clauses, r.with(), sign)) continue;
                hits.add(new Hit(r.code(), sign, r.reason(), r.department(), r.crisis()));
                break;
            }
        }
        for (String clause : clauses) {
            Matcher m = HIGH_FEVER.matcher(clause);
            if (m.find() && !negated(clause, m.start())) { hits.add(new Hit("HIGH_FEVER", m.group(), "体温 40 ℃ 以上需要尽快就医", null, false)); break; }
        }
        hits.sort((a, b) -> Boolean.compare(b.crisis(), a.crisis()));
        return hits;
    }

    /** Patient-facing message for the hits; null when there are none. */
    public static String advice(List<Hit> hits) {
        if (hits == null || hits.isEmpty()) return null;
        Hit top = hits.get(0);
        if (top.crisis()) {
            return "听到您现在很难受，您的安全最重要。如果有伤害自己的打算或已经做了什么，请立即拨打 120 或 110；"
                    + "也可以拨打全国心理援助热线 12356，或请身边的人陪着您去最近的医院急诊。线上问诊不能代替紧急帮助。";
        }
        return "您提到的「" + top.sign() + "」" + top.reason() + "。请立即拨打 120，或尽快到最近的医院急诊，不要等待线上问诊或挂普通门诊。";
    }

    private static String firstAffirmed(String clause, List<String> words) {
        for (String w : words) {
            int at = clause.indexOf(w);
            while (at >= 0) {
                if (!negated(clause, at)) return w;
                at = clause.indexOf(w, at + 1);
            }
        }
        return null;
    }
    private static boolean anyAffirmed(String[] clauses, List<String> words, String except) {
        for (String clause : clauses) {
            String w = firstAffirmed(clause, words);
            if (w != null && !except.contains(w)) return true;
        }
        return false;
    }
    /** "没有胸痛", "否认呕血黑便", "无抽搐", "不想死" count as negated. */
    private static boolean negated(String clause, int at) {
        String before = clause.substring(Math.max(0, at - 8), at);
        for (String c : CONTRASTS) {
            int i = before.lastIndexOf(c);
            if (i >= 0) before = before.substring(i + c.length());
        }
        for (String n : WORD_NEGATIONS) if (before.contains(n)) return true;
        for (String n : CHAR_NEGATIONS) if (before.endsWith(n)) return true;
        return false;
    }
}
