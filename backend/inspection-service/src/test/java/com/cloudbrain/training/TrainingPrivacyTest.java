package com.cloudbrain.training;

import com.cloudbrain.training.StagedContracts.Privacy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingPrivacyTest {

    @Test
    void detectsIdentifiersWithWhitespaceAndPunctuationSeparators() {
        Privacy privacy = TrainingPrivacy.tokens("张三", "138-0000-1234", "student-001", "REG/2026/001");

        assertThat(TrainingPrivacy.contains(privacy, "患者：张 三，电话：138 0000 1234")).isTrue();
        assertThat(TrainingPrivacy.contains(privacy, "账号 student 001，挂号 REG-2026-001")).isTrue();
        assertThat(TrainingPrivacy.contains(privacy, "本题仅有普通教学内容")).isFalse();
    }

    @Test
    void privacyJsonContainsHashesOnly() throws Exception {
        Privacy privacy = TrainingPrivacy.tokens("张三", "138-0000-1234", "student-001", "REG/2026/001");
        String json = new ObjectMapper().writeValueAsString(privacy);

        assertThat(json).doesNotContain("张三", "138-0000-1234", "student-001", "REG/2026/001");
        assertThat(json).contains("salt", "tokens");
    }

    @Test
    void redactAcceptsVisitsWithMissingOptionalIdentifiers() {
        var ids = new TrainingVisitReader.Identifiers("张三", null, null, "REG-1");
        assertThat(TrainingPrivacy.redact("患者张三，挂号 REG-1", ids))
                .doesNotContain("张三", "REG-1");
    }

    @Test
    void redactRemovesSeparatorsAndInternalMediaReferences() {
        var ids = new TrainingVisitReader.Identifiers("张三", "13800001234", "student-001", "REG-2026-001");
        String value = TrainingPrivacy.redact("张\u200B三 / training/orders/11/image.png，电话 138 0000 1234", ids);
        assertThat(value).doesNotContain("张三", "training/orders/11", "138 0000 1234");
        assertThat(TrainingPrivacy.unsafe("患者ID: p-77")).isTrue();
    }
}
