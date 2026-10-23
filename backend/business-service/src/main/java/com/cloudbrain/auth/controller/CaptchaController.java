package com.cloudbrain.auth.controller;

import com.cloudbrain.auth.dto.CaptchaSendRequest;
import com.cloudbrain.auth.dto.CaptchaSendResponse;
import com.cloudbrain.auth.dto.CaptchaVerifyRequest;
import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.common.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/captcha")
public class CaptchaController {

    private final CaptchaService captchaService;

    public CaptchaController(CaptchaService captchaService) {
        this.captchaService = captchaService;
    }

    @PostMapping("/send")
    public Result<CaptchaSendResponse> send(@Valid @RequestBody CaptchaSendRequest request) {
        return Result.success(captchaService.send(request.phone()));
    }

    @PostMapping("/verify")
    public Result<Boolean> verify(@Valid @RequestBody CaptchaVerifyRequest request) {
        captchaService.verify(request.captchaToken(), request.captchaCode());
        return Result.success(true);
    }
}
