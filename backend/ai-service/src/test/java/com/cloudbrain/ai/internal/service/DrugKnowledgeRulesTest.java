package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest.Item;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rule evaluation only. The drug data below is made up for the test (names and limits are placeholders, not
 * clinical values); the real table is filled by pharmacists from package inserts.
 */
class DrugKnowledgeRulesTest {
    static DrugKnowledgeRules.Drug drug(long id, String name, String aliases, String drugClass, String unit, String maxSingle, String maxDaily, String contra) {
        return new DrugKnowledgeRules.Drug(id, name, aliases == null ? List.of(name) : List.of((name + "," + aliases).split(",")), drugClass, unit,
                maxSingle == null ? null : new BigDecimal(maxSingle), maxDaily == null ? null : new BigDecimal(maxDaily),
                contra == null ? List.of() : List.of(contra.split(";")), null, null, null, "测试数据", "UNREVIEWED");
    }
    final List<DrugKnowledgeRules.Drug> drugs = List.of(
            drug(1, "测试药甲", "甲片", "测试类甲", "mg", "100", "300", "测试禁忌病"),
            drug(2, "测试药乙", null, "测试类乙", "g", null, null, null),
            drug(3, "测试药丙", null, "测试类乙", "mg", null, null, null));
    final List<DrugKnowledgeRules.Interaction> interactions = List.of(
            new DrugKnowledgeRules.Interaction(1, "测试药甲", "测试类乙", "HIGH", "合用风险高", "测试数据", "UNREVIEWED"));

    static InternalAiPrescriptionCheckRequest req(String diagnosis, String allergy, Item... items) {
        return new InternalAiPrescriptionCheckRequest(1L, null, allergy, diagnosis, List.of(items));
    }
    static Item item(String name, String dosage, String frequency) {
        return new Item(name, "", dosage, frequency, "口服", "1", null);
    }

    @Test void emptyKnowledgeBaseProducesNoFindingsAndSaysSo() {
        var r = DrugKnowledgeRules.check(List.of(), List.of(), req("感冒", "", item("测试药甲片", "50mg", "每日3次")));
        assertThat(r.findings()).isEmpty();
        assertThat(r.configured()).isFalse();
        assertThat(InternalPrescriptionReviewService.coverage(r)).contains("尚未配置");
    }

    @Test void doseLimitsUseTheRuleUnitAndFrequency() {
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("", "", item("测试药甲片", "150mg", "每日1次"))).findings())
                .extracting(DrugKnowledgeRules.Finding::message).anyMatch(m -> m.contains("单次剂量 150mg 超过上限 100mg"));
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("", "", item("测试药甲", "100mg", "每日4次"))).findings())
                .extracting(DrugKnowledgeRules.Finding::message).anyMatch(m -> m.contains("每日剂量 400mg 超过上限 300mg"));
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("", "", item("测试药甲", "100mg", "tid"))).findings()).isEmpty();
        // A different unit is never converted, so it is not compared.
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("", "", item("测试药甲", "0.5g", "每日3次"))).findings()).isEmpty();
    }

    @Test void contraindicationAndClassAllergyRespectNegation() {
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("测试禁忌病", "", item("测试药甲", "", ""))).findings())
                .extracting(DrugKnowledgeRules.Finding::level).containsExactly("high");
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("否认测试禁忌病", "", item("测试药甲", "", ""))).findings()).isEmpty();
        assertThat(DrugKnowledgeRules.check(drugs, List.of(), req("", "测试类乙过敏", item("测试药丙", "", ""))).findings())
                .extracting(DrugKnowledgeRules.Finding::message).anyMatch(m -> m.contains("属于测试类乙"));
    }

    @Test void interactionsMatchByNameOrClassOnce() {
        var r = DrugKnowledgeRules.check(drugs, interactions, req("", "", item("测试药甲", "", ""), item("测试药乙", "", ""), item("测试药丙", "", "")));
        assertThat(r.findings()).extracting(DrugKnowledgeRules.Finding::message)
                .containsExactly("测试药甲 与 测试药乙：合用风险高", "测试药甲 与 测试药丙：合用风险高");
        assertThat(r.findings()).allMatch(f -> "high".equals(f.level()));
    }

    @Test void drugsMissingFromTheBaseAreListed() {
        var r = DrugKnowledgeRules.check(drugs, interactions, req("", "", item("测试药甲", "", ""), item("某未收录药", "", "")));
        assertThat(r.unknownDrugs()).containsExactly("某未收录药");
        assertThat(InternalPrescriptionReviewService.coverage(r)).contains("某未收录药");
    }

    @Test void frequencyAndAmountParsing() {
        assertThat(DrugKnowledgeRules.timesPerDay("每日 3 次")).isEqualTo(3);
        assertThat(DrugKnowledgeRules.timesPerDay("bid")).isEqualTo(2);
        assertThat(DrugKnowledgeRules.timesPerDay("必要时")).isNull();
        assertThat(DrugKnowledgeRules.amount("0.3g", "g")).isEqualByComparingTo("0.3");
        assertThat(DrugKnowledgeRules.amount("0.3g", "mg")).isNull();
    }
}
