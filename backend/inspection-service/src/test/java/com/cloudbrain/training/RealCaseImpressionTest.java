package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RealCaseImpressionTest {
    @Test
    void retainsMultilinePartsAndAcceptsBothColonStyles() {
        String text = "首要诊断: 急性脑梗死\r\n鉴别诊断：脑出血\r\n低血糖\r\n下一步：\r\n完善头颅CT\r\n监测血压";
        assertThat(TrainingService.impressionPart(text, "鉴别诊断")).isEqualTo("脑出血\n低血糖");
        assertThat(TrainingService.impressionPart(text, "下一步")).isEqualTo("完善头颅CT\n监测血压");
        TrainingService.requireRealImpression(text);
    }

    @Test
    void realCaseNeedsEachPartRatherThanACharacterCount() {
        assertThat(TrainingService.impressionPart("首要诊断：急性脑梗死\n鉴别诊断：脑出血\n下一步：完善头颅CT", "鉴别诊断")).isEqualTo("脑出血");
        TrainingService.requireRealImpression("首要诊断：急性脑梗死\n鉴别诊断：脑出血、低血糖\n下一步：完善头颅CT");
        assertThatThrownBy(() -> TrainingService.requireRealImpression("首要诊断：急性脑梗死。鉴别诊断写在同一段里，字数已经超过三十。"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("鉴别诊断");
        assertThatThrownBy(() -> TrainingService.requireRealImpression("首要诊断：脑\n鉴别诊断：脑出血\n下一步：复查"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("首要诊断");
    }
}
