package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.controller.AdminDrugKnowledgeController.Drug;
import com.cloudbrain.admin.controller.AdminDrugKnowledgeController.Interaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Entries come from pharmacists; the server only checks completeness and consistency. Values here are placeholders. */
class AdminDrugKnowledgeControllerTest {
    static Drug drug(String unit, String single, String daily, String review, String by) {
        return new Drug(null, " 测试药 ", null, null, null, null, unit, single == null ? null : new BigDecimal(single),
                daily == null ? null : new BigDecimal(daily), null, null, null, null, null, null, " 说明书 ", review, by, true, null);
    }

    @Test
    void drugIsNormalizedAndChecked() {
        Drug d = AdminDrugKnowledgeController.validate(drug("mg", "10", "30", null, null));
        assertThat(d.genericName()).isEqualTo("测试药");
        assertThat(d.reviewStatus()).isEqualTo("UNREVIEWED");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(drug(null, "10", null, null, null))).hasMessageContaining("剂量单位");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(drug("mg", "40", "30", null, null))).hasMessageContaining("不能大于");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(drug("mg", "-1", null, null, null))).hasMessageContaining("正数");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(drug("mg", null, null, "REVIEWED", " "))).hasMessageContaining("审核药师");
        assertThat(AdminDrugKnowledgeController.validate(drug("mg", null, null, "reviewed", "药师甲")).reviewStatus()).isEqualTo("REVIEWED");
    }

    @Test
    void interactionNeedsTwoDifferentSubjectsAndAKnownSeverity() {
        assertThat(AdminDrugKnowledgeController.validate(new Interaction(null, "甲", "乙", "mid", "说明", "依据", null, null, true, null)).severity())
                .isEqualTo("MID");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(new Interaction(null, "甲", "甲", "HIGH", "说明", "依据", null, null, true, null)))
                .hasMessageContaining("不能相同");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(new Interaction(null, "甲", "乙", "SEVERE", "说明", "依据", null, null, true, null)))
                .hasMessageContaining("严重程度");
        assertThatThrownBy(() -> AdminDrugKnowledgeController.validate(new Interaction(null, "甲", "乙", "LOW", "说明", " ", null, null, true, null)))
                .hasMessageContaining("依据");
    }
}
