package com.cloudbrain.common.training;

import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrainingDeidentifyContractsTest {
    @Test
    void rejectsPartialAiDraftsBeforeTheyCanBecomeReviewable() {
        var result = new TrainingDeidentifyContracts.Result("标题", "分诊", "问诊", "场景", "报告", List.of(), true);
        assertThatThrownBy(() -> TrainingDeidentifyContracts.requireComplete(result))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void acceptsCompleteBoundedAiDraft() {
        var result = new TrainingDeidentifyContracts.Result(
                "胸部影像教学病例", "推荐呼吸科，风险等级：中（仅供参考）", "主诉与现病史的脱敏教学摘要",
                "围绕症状、影像和检验进行分阶段教学", "检查所见和检验结果摘要",
                List.of("请核对异常标记与原始所见"), true);
        TrainingDeidentifyContracts.requireComplete(result);
    }
}
