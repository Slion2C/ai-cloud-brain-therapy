package com.cloudbrain.auth.service;

import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class CaptchaService {

    private static final long EXPIRE_SECONDS = 300;
    private final AuthProperties properties;
    private final AlibabaDypnsCaptchaSender aliyunSender;
    private final Map<String, CaptchaRecord> captchaStore = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Instant> nextSendAt = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public CaptchaService(AuthProperties properties) {
        this(properties, properties.isAliyunCaptchaConfigured()
                ? new AlibabaDypnsCaptchaSender(properties) : null, Clock.systemUTC());
    }

    CaptchaService(AuthProperties properties, AlibabaDypnsCaptchaSender sender, Clock clock) {
        this.properties = properties;
        this.aliyunSender = sender;
        this.clock = clock;
    }

    public CaptchaSendResponse send(String phone) {
        if (properties.isAliyunCaptchaRequested() && !properties.isAliyunCaptchaConfigured()) {
            throw new BusinessException(503, "短信认证服务未配置完整");
        }
        String token = "captcha-" + UUID.randomUUID();
        Instant now = clock.instant();
        captchaStore.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
        if (aliyunSender != null) {
            nextSendAt.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
            Instant reservation = now.plusSeconds(60);
            nextSendAt.compute(phone, (key, deadline) -> {
                if (deadline != null && deadline.isAfter(now)) {
                    throw new BusinessException(429, "验证码发送过于频繁，请60秒后重试");
                }
                return reservation;
            });
            try {
                aliyunSender.send(phone);
                nextSendAt.replace(phone, reservation, clock.instant().plusSeconds(60));
            } catch (RuntimeException failure) {
                if (!(failure instanceof BusinessException business) || business.getCode() != 429) {
                    nextSendAt.remove(phone, reservation);
                }
                throw failure;
            }
            captchaStore.put(token, new CaptchaRecord(phone, null, clock.instant().plusSeconds(EXPIRE_SECONDS), true));
        } else {
            captchaStore.put(token, new CaptchaRecord(phone, properties.getMockCaptchaCode(), now.plusSeconds(EXPIRE_SECONDS), false));
        }
        return new CaptchaSendResponse(token, (int) EXPIRE_SECONDS);
    }

    public void verify(String captchaToken, String captchaCode) {
        verify(captchaToken, captchaCode, null);
    }

    public void verify(String captchaToken, String captchaCode, String expectedPhone) {
        if (captchaToken == null || captchaToken.isBlank()) {
            throw new BusinessException("请先获取验证码");
        }
        CaptchaRecord record = captchaStore.get(captchaToken);
        if (record == null) {
            throw new BusinessException("验证码不存在");
        }
        if (!clock.instant().isBefore(record.expiresAt())) {
            captchaStore.remove(captchaToken);
            throw new BusinessException("验证码已过期");
        }
        if (expectedPhone != null && !expectedPhone.isBlank()
                && !expectedPhone.equals(record.phone())) {
            throw new BusinessException("验证码与手机号不匹配");
        }
        if (record.remoteProvider()) {
            if (aliyunSender == null) {
                throw new BusinessException(503, "短信认证服务不可用");
            }
            synchronized (record) {
                if (captchaStore.get(captchaToken) != record) throw new BusinessException("验证码不存在");
                aliyunSender.verify(record.phone(), captchaCode);
                captchaStore.remove(captchaToken, record);
            }
            return;
        }
        if (!record.code().equals(captchaCode)) {
            throw new BusinessException("验证码错误");
        }
    }

    private record CaptchaRecord(String phone, String code, Instant expiresAt, boolean remoteProvider) {
    }
}
