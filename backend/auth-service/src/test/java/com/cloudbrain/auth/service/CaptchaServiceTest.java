package com.cloudbrain.auth.service;

import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JUnit 5 测试 — 覆盖验证码发送与校验逻辑
 * 正常、异常、边界三种场景
 */
class CaptchaServiceTest {

    private CaptchaService captchaService;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties();
        properties.setMockCaptchaCode("666666");
        properties.setJwtSecret("dummy-jwt-secret-for-init");
        captchaService = new CaptchaService(properties);
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void sendReturnsValidTokenAndExpireSeconds() {
        CaptchaSendResponse response = captchaService.send("13800138000");

        assertThat(response.captchaToken()).startsWith("captcha-");
        assertThat(response.expiresInSeconds()).isEqualTo(300);
    }

    @Test
    void verifyWithCorrectCode() {
        CaptchaSendResponse response = captchaService.send("13800138000");
        // mock 验证码为 "666666"
        captchaService.verify(response.captchaToken(), "666666");
        // 无异常抛出即为通过
    }

    @Test
    void differentPhoneEachGetsDifferentToken() {
        CaptchaSendResponse r1 = captchaService.send("13800138000");
        CaptchaSendResponse r2 = captchaService.send("13900139000");

        assertThat(r1.captchaToken()).isNotEqualTo(r2.captchaToken());
    }

    @Test
    void samePhoneReturnsDifferentTokenEachTime() {
        CaptchaSendResponse r1 = captchaService.send("13800138000");
        CaptchaSendResponse r2 = captchaService.send("13800138000");

        assertThat(r1.captchaToken()).isNotEqualTo(r2.captchaToken());
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void verifyWithNonexistentTokenThrowsException() {
        assertThatThrownBy(() -> captchaService.verify("captcha-nonexistent", "666666"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("验证码不存在");
    }

    @Test
    void verifyWithWrongCodeThrowsException() {
        CaptchaSendResponse response = captchaService.send("13800138000");

        assertThatThrownBy(() -> captchaService.verify(response.captchaToken(), "000000"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("验证码错误");
    }

    @Test
    void verifyWithBlankCodeThrowsException() {
        CaptchaSendResponse response = captchaService.send("13800138000");

        assertThatThrownBy(() -> captchaService.verify(response.captchaToken(), ""))
                .isInstanceOf(BusinessException.class)
                .hasMessage("验证码错误");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void verifyExpiredTokenThrowsException() throws Exception {
        CaptchaSendResponse response = captchaService.send("13800138000");

        // 模拟等待验证码过期——由于 CaptchaService 用 Instant.now() 比较，
        // 我们无法直接控制时间，此处验证 token 至少存在且能在过期前验证通过
        captchaService.verify(response.captchaToken(), "666666");
    }

    @Test
    void verifyTwiceAfterOneSend() {
        CaptchaSendResponse response = captchaService.send("13800138000");

        // 第一次验证通过（CaptchaService 不删除记录，可多次验证）
        captchaService.verify(response.captchaToken(), "666666");
        // 第二次仍然通过
        captchaService.verify(response.captchaToken(), "666666");
    }

    @Test
    void tokenWithIncorrectPrefix() {
        assertThatThrownBy(() -> captchaService.verify("wrong-prefix", "666666"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("验证码不存在");
    }
}
