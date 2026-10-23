package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.controller.AdminLabCriticalRuleController.Rule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Rules are entered by the lab department; the server only checks that each one is complete and consistent. */
class AdminLabCriticalRuleControllerTest {

    static Rule rule(String profile, String code, String name, String unit, String low, String high, String basis) {
        return new Rule(null, profile, code, name, unit, low == null ? null : new BigDecimal(low), high == null ? null : new BigDecimal(high),
                null, null, null, basis, true, null);
    }

    @Test
    void aCompleteRuleIsNormalized() {
        Rule r = AdminLabCriticalRuleController.validate(rule(" GLUCOSE ", "GLU", " ", " mmol/L ", "2.8", "25", " 本院危急值制度 2026 版 "));
        assertThat(r.profileCode()).isEqualTo("GLUCOSE");
        assertThat(r.indicatorName()).isNull();
        assertThat(r.unit()).isEqualTo("mmol/L");
        assertThat(r.basis()).isEqualTo("本院危急值制度 2026 版");
    }

    @Test
    void incompleteOrInconsistentRulesAreRejected() {
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule(null, null, null, "mmol/L", "1", null, "制度"))).hasMessageContaining("编码或指标名称");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule(null, null, "血钾", " ", "1", null, "制度"))).hasMessageContaining("单位");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule(null, null, "血钾", "mmol/L", null, null, "制度"))).hasMessageContaining("下限或上限");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule(null, null, "血钾", "mmol/L", "6.5", "2.5", "制度"))).hasMessageContaining("小于上限");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule(null, null, "血钾", "mmol/L", "2.5", null, " "))).hasMessageContaining("制度依据");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule("CBC", "GLU", null, "mmol/L", "2.8", null, "制度"))).hasMessageContaining("不属于所选检验类型");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(rule("XYZ", null, "血钾", "mmol/L", "2.5", null, "制度"))).hasMessageContaining("检验类型");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(new Rule(null, null, null, "血钾", "mmol/L", new BigDecimal("2.5"), null,
                30, 10, null, "制度", true, null))).hasMessageContaining("年龄");
        assertThatThrownBy(() -> AdminLabCriticalRuleController.validate(new Rule(null, null, null, "血钾", "mmol/L", new BigDecimal("2.5"), null,
                null, null, "未知", "制度", true, null))).hasMessageContaining("性别");
    }
}
