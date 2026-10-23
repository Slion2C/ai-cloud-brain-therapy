package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Finding;
import com.cloudbrain.common.training.TrainingDeidentifyContracts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrainingDeidentifyFidelityTest {
    @Test
    void bindsLabValueUnitReferenceAndFlagToMetricName() {
        var source = new StagedContracts.ResultContent(List.of(), List.of(
                new StagedContracts.LabBlock("血常规", List.of(
                        new StagedContracts.LabMetric(0, "WBC", "3.2", "mmol/L", "4.0-10.0")))));
        var key = new StagedContracts.ResultKey(List.of(new StagedContracts.LabKey(0, "LOW", "")), List.of());
        var result = new TrainingDeidentifyContracts.Result("标题", "分诊", "问诊", "教学", "WBC 3.2 mmol/L，参考 4.0-10.0，LOW", List.of("复核"), true);
        TrainingDeidentifyFidelity.validate(source, key, result);

        var swapped = new TrainingDeidentifyContracts.Result("标题", "分诊", "问诊", "教学", "WBC 4.0 mmol/L，参考 3.2-10.0，LOW", List.of("复核"), true);
        assertThatThrownBy(() -> TrainingDeidentifyFidelity.validate(source, key, swapped))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("关键字段关系");
    }

    @Test
    void bindsNegativeImageFindingToItsAnatomicalAnchor() {
        var finding = new Finding("胸腔", "NORMAL", "未见积液", "", "AI", List.of(), "");
        var source = new StagedContracts.ResultContent(List.of(new StagedContracts.ExamBlock("胸部 CT", "", 0, List.of(), List.of(finding), List.of(), List.of())), List.of());
        var result = new TrainingDeidentifyContracts.Result("标题", "分诊", "问诊", "教学", "胸腔：未见积液", List.of("复核"), true);
        TrainingDeidentifyFidelity.validate(source, new StagedContracts.ResultKey(List.of(), List.of()), result);

        var moved = new TrainingDeidentifyContracts.Result("标题", "分诊", "问诊", "教学", "肺部：未见积液；胸腔：有积液", List.of("复核"), true);
        assertThatThrownBy(() -> TrainingDeidentifyFidelity.validate(source, new StagedContracts.ResultKey(List.of(), List.of()), moved))
                .isInstanceOf(BusinessException.class);
    }
}
