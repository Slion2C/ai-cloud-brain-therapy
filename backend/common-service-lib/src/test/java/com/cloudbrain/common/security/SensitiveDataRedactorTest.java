package com.cloudbrain.common.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDataRedactorTest {

    @Test
    void redactsDirectIdentifiersAndCredentials() {
        String input = "电话13812345678，座机010-87654321，身份证11010119900307123X，邮箱a.b@example.com，"
                + "住址：辽宁省沈阳市浑南区某路1号，Authorization: Bearer abcdefgh12345678，"
                + "password=secret123，access_token: tok_12345678，eyJhbGciOiJIUzI1NiJ9.abcdefgh12345678.abcdefgh12345678";
        String out = SensitiveDataRedactor.redact(input);
        assertThat(out).doesNotContain("13812345678", "87654321", "11010119900307123X", "a.b@example.com",
                "浑南区某路1号", "abcdefgh12345678", "secret123", "tok_12345678", "eyJhbGciOiJIUzI1NiJ9");
        assertThat(out).contains("[电话已隐去]", "[身份证号已隐去]", "[邮箱已隐去]", "[地址已隐去]", "[令牌已隐去]", "[已隐去]");
    }

    @Test
    void redactsLabelledPatientIdentityAndPreservesClinicalValues() {
        String input = "姓名：张三，患者编号：REG-2026-001，手机号：13900139000；"
                + "白细胞 12.3 ×10^9/L，2026-09-28 复查，单号 20260928001";
        String out = SensitiveDataRedactor.redact(input);
        assertThat(out).doesNotContain("张三", "REG-2026-001", "13900139000");
        assertThat(out).contains("白细胞 12.3", "2026-09-28", "单号 20260928001");
    }

    @Test
    void maskPhoneKeepsReadablePrefixAndSuffix() {
        assertThat(SensitiveDataRedactor.maskPhone("13800138000")).isEqualTo("138****8000");
        assertThat(SensitiveDataRedactor.maskPhone(null)).isNull();
        assertThat(SensitiveDataRedactor.maskPhone("")).isEmpty();
        assertThat(SensitiveDataRedactor.maskPhone("123")).isEqualTo("****");
    }

    @Test
    void redactReturnsNullAndEmptyUnchanged() {
        assertThat(SensitiveDataRedactor.redact(null)).isNull();
        assertThat(SensitiveDataRedactor.redact("")).isEmpty();
    }
}
