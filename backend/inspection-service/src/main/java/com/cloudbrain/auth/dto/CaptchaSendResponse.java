package com.cloudbrain.auth.dto;

public record CaptchaSendResponse(String captchaToken, Integer expiresInSeconds) {
}
