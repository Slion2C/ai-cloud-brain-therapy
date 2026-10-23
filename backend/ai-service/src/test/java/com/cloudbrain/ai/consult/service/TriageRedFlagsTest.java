package com.cloudbrain.ai.consult.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Patient wording of common emergency signs, negations and everyday complaints that must not trigger. */
class TriageRedFlagsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "今天下午开始剧烈胸痛，喘不上气|CHEST",
            "胸口痛，一直出冷汗|CHEST_PLUS",
            "胸痛半小时，往左肩放射|CHEST_PLUS",
            "我爸突然嘴歪，说话不清|STROKE",
            "早上起来一侧手脚无力|STROKE",
            "憋得慌，嘴唇发紫|BREATH",
            "孩子刚才抽搐了两分钟|CONSCIOUS",
            "在厕所晕倒了一次|CONSCIOUS",
            "全身无力后晕倒|CONSCIOUS",
            "之前没有胸痛，但现在胸痛难忍|CHEST",
            "今天呕血两次|BLEED",
            "突然头痛欲裂|HEADACHE",
            "头痛，还喷射样呕吐|HEADACHE_PLUS",
            "肚子痛得受不了，摸着很硬|ABDOMEN",
            "吃完虾喉咙发紧|ANAPHYLAXIS",
            "孩子误服了奶奶的降压药|POISON",
            "怀孕两个月，今天见红|PREGNANCY",
            "刚才车祸，腿动不了|TRAUMA",
            "发烧40度，浑身没劲|HIGH_FEVER",
            "体温40.5℃|HIGH_FEVER",
    })
    void recognisesEmergencySigns(String text, String code) {
        assertThat(TriageRedFlags.scan(text)).extracting(TriageRedFlags.Hit::code).contains(code);
        assertThat(TriageRedFlags.advice(TriageRedFlags.scan(text))).contains("120");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "咳嗽三天，有点咽痛",
            "没有胸痛，就是有点胸闷",
            "否认呕血黑便",
            "不想吃饭，有点乏力",
            "头痛两天，吃了止痛药好一点",
            "胃有点不舒服，饭后胀",
            "发烧38度5",
            "以前怀孕时很顺利，现在膝盖疼",
            "无抽搐，无晕厥",
            "否认胸痛、呕血、黑便",
            "",
    })
    void everydayComplaintsDoNotTrigger(String text) {
        assertThat(TriageRedFlags.scan(text)).isEmpty();
        assertThat(TriageRedFlags.advice(TriageRedFlags.scan(text))).isNull();
    }

    @Test
    void selfHarmComesFirstAndPointsToCrisisLines() {
        List<TriageRedFlags.Hit> hits = TriageRedFlags.scan("最近睡不着，胸痛难忍，有时候觉得不想活了");
        assertThat(hits.get(0).code()).isEqualTo("SELF_HARM");
        assertThat(hits).extracting(TriageRedFlags.Hit::code).contains("CHEST");
        String advice = TriageRedFlags.advice(hits);
        assertThat(advice).contains("120").contains("110").contains("12356");
        assertThat(TriageRedFlags.scan("我不想死，只是很累")).isEmpty();
    }

    @Test
    void pairedSignsNeedBothParts() {
        assertThat(TriageRedFlags.scan("胸痛")).isEmpty();
        assertThat(TriageRedFlags.scan("出了一身冷汗")).isEmpty();
        assertThat(TriageRedFlags.scan("胸痛；后来出冷汗")).extracting(TriageRedFlags.Hit::code).containsExactly("CHEST_PLUS");
        assertThat(TriageRedFlags.scan("怀孕了")).isEmpty();
    }

    @Test
    void adviceNamesTheSignAndSuggestsADepartmentOnlyWhereOneFits() {
        List<TriageRedFlags.Hit> stroke = TriageRedFlags.scan("突然说话不清");
        assertThat(TriageRedFlags.advice(stroke)).contains("说话不清").contains("急诊");
        assertThat(stroke.get(0).department()).isEqualTo("神经内科");
        assertThat(TriageRedFlags.scan("今天吐血了").get(0).department()).isNull();
    }
}
