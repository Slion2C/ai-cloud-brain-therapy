package com.cloudbrain.auth.service;

import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CaptchaService {

    private static final long EXPIRE_SECONDS = 300;
    private final AuthProperties properties;
    private final Map<String, CaptchaRecord> captchaStore = new ConcurrentHashMap<>();

    public CaptchaService(AuthProperties properties) {
        this.properties = properties;
    }

    public CaptchaSendResponse send(String phone) {
        String token = "captcha-" + UUID.randomUUID();
        captchaStore.put(token, new CaptchaRecord(phone, properties.getMockCaptchaCode(), Instant.now().plusSeconds(EXPIRE_SECONDS)));
        return new CaptchaSendResponse(token, (int) EXPIRE_SECONDS);
    }

    public void verify(String captchaToken, String captchaCode) {
        CaptchaRecord record = captchaStore.get(captchaToken);
        if (record == null) {
            throw new BusinessException("验证码不存在");
        }
        if (Instant.now().isAfter(record.expiresAt())) {
            captchaStore.remove(captchaToken);
            throw new BusinessException("验证码已过期");
        }
        if (!record.code().equals(captchaCode)) {
            throw new BusinessException("验证码错误");
        }
    }

    private record CaptchaRecord(String phone, String code, Instant expiresAt) {
    }
}
