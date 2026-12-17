package com.cloudbrain.common.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataIntegrityServiceTest {

    @Test
    void computesStandardMd5Vector() {
        assertThat(DataIntegrityService.md5Hex("abc")).isEqualTo("900150983cd24fb0d6963f7d28e17f72");
        assertThat(DataIntegrityService.md5Hex("中文数据")).isEqualTo("679a05cffa54031f5d779f714d6e3edf");
    }

    @Test
    void verifiesIntegrityAndDetectsTampering() {
        String original = "{\"diagnosis\":\"急性上呼吸道感染\"}";
        String digest = DataIntegrityService.md5Hex(original);
        assertThat(DataIntegrityService.verifyMd5(original, digest)).isTrue();
        assertThat(DataIntegrityService.verifyMd5(original, digest.toUpperCase())).isTrue();
        assertThat(DataIntegrityService.verifyMd5("{\"diagnosis\":\"被篡改\"}", digest)).isFalse();
        assertThat(DataIntegrityService.verifyMd5(original, "invalid")).isFalse();
        assertThat(DataIntegrityService.verifyMd5(null, digest)).isFalse();
    }

    @Test
    void rejectsNullContent() {
        assertThatThrownBy(() -> DataIntegrityService.md5Hex((String) null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
