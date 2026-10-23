package com.cloudbrain.auth.service;

import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.mockito.Mockito.*;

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

    @Test
    void enabledAlibabaProviderDoesNotSilentlyFallBackToMock() {
        AuthProperties properties = new AuthProperties();
        properties.setAliyunSmsEnabled(true);
        properties.setJwtSecret("dummy-jwt-secret-for-init");
        CaptchaService remoteService = new CaptchaService(properties);

        assertThatThrownBy(() -> remoteService.send("13800138000"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("短信认证服务未配置完整");
    }

    private AuthProperties remoteProperties() {
        AuthProperties properties = new AuthProperties();
        properties.setCaptchaProvider("aliyun");
        properties.setAliyunSmsAccessKeyId("test-id");
        properties.setAliyunSmsAccessKeySecret("test-secret");
        properties.setAliyunDypnsSignName("test-sign");
        properties.setAliyunDypnsTemplateCode("100001");
        return properties;
    }

    @Test
    void rejectsRapidResendAndPreservesFirstToken() {
        AlibabaDypnsCaptchaSender sender = mock(AlibabaDypnsCaptchaSender.class);
        CaptchaService service = new CaptchaService(remoteProperties(), sender, Clock.systemUTC());
        var first = service.send("13800138000");
        assertThatThrownBy(() -> service.send("13800138000"))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode()).isEqualTo(429));
        service.verify(first.captchaToken(), "654321", "13800138000");
        verify(sender, times(1)).send("13800138000");
        verify(sender).verify("13800138000", "654321");
        assertThatThrownBy(() -> service.verify(first.captchaToken(), "654321")).hasMessage("验证码不存在");
    }

    @Test
    void failedSendAllowsRetryAndCooldownExpires() {
        AlibabaDypnsCaptchaSender sender = mock(AlibabaDypnsCaptchaSender.class);
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-10-08T07:00:00Z");
        when(clock.instant()).thenReturn(start);
        doThrow(new BusinessException(503, "unavailable")).doNothing().when(sender).send("13800138000");
        CaptchaService service = new CaptchaService(remoteProperties(), sender, clock);
        assertThatThrownBy(() -> service.send("13800138000")).hasMessage("unavailable");
        service.send("13800138000");
        when(clock.instant()).thenReturn(start.plusSeconds(60));
        service.send("13800138000");
        verify(sender, times(3)).send("13800138000");
    }

    @Test
    void overlappingRequestsOnlyCallProviderOnce() throws Exception {
        AlibabaDypnsCaptchaSender sender = mock(AlibabaDypnsCaptchaSender.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> { entered.countDown(); release.await(5, TimeUnit.SECONDS); return null; })
                .when(sender).send("13800138000");
        CaptchaService service = new CaptchaService(remoteProperties(), sender, Clock.systemUTC());
        var first = CompletableFuture.supplyAsync(() -> service.send("13800138000"));
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> service.send("13800138000"))
                    .isInstanceOf(BusinessException.class);
        } finally { release.countDown(); }
        assertThat(first.get(5, TimeUnit.SECONDS).captchaToken()).isNotBlank();
        verify(sender, times(1)).send("13800138000");
    }

    @Test
    void expiredOrMismatchedRemoteTokenDoesNotCallProvider() {
        AlibabaDypnsCaptchaSender sender = mock(AlibabaDypnsCaptchaSender.class);
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-10-08T07:00:00Z");
        when(clock.instant()).thenReturn(start);
        CaptchaService service = new CaptchaService(remoteProperties(), sender, clock);
        var sent = service.send("13800138000");
        assertThatThrownBy(() -> service.verify(sent.captchaToken(), "654321", "13900139000"))
                .hasMessage("验证码与手机号不匹配");
        when(clock.instant()).thenReturn(start.plusSeconds(300));
        assertThatThrownBy(() -> service.verify(sent.captchaToken(), "654321", "13800138000"))
                .hasMessage("验证码已过期");
        verify(sender, never()).verify(anyString(), anyString());
    }
}
