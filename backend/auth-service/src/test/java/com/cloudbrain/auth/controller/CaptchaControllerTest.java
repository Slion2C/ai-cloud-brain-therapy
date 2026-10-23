package com.cloudbrain.auth.controller;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.auth.dto.CaptchaVerifyRequest;
import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.common.Result;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CaptchaControllerTest {

    private final CaptchaService captchaService = mock(CaptchaService.class);
    private final CaptchaController controller = new CaptchaController(captchaService);

    @Test
    void sendReturnsCaptchaToken() {
        when(captchaService.send("13800138000"))
                .thenReturn(new CaptchaSendResponse("captcha-abc", 300));

        Result<CaptchaSendResponse> result = controller.send(new CaptchaSendRequest("13800138000"));

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().captchaToken()).isEqualTo("captcha-abc");
        assertThat(result.data().expiresInSeconds()).isEqualTo(300);
    }

    @Test
    void verifyWithCorrectCodeReturnsTrue() {
        doNothing().when(captchaService).verify("captcha-abc", "123456");

        Result<Boolean> result = controller.verify(new CaptchaVerifyRequest("captcha-abc", "123456"));

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data()).isTrue();
    }
}
