package com.cloudbrain.common.internal;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.util.StringUtils;

public class InternalSignatureService {

    public static final String HEADER_SERVICE = "X-Internal-Service";
    public static final String HEADER_KEY_ID = "X-Internal-Key-Id";
    public static final String HEADER_TIMESTAMP = "X-Internal-Timestamp";
    public static final String HEADER_SIGNATURE = "X-Internal-Signature";

    private final InternalServiceProperties properties;
    private final Map<String, String> verificationSecrets = new LinkedHashMap<>();

    public InternalSignatureService(InternalServiceProperties properties) {
        this.properties = properties;
        verificationSecrets.put(currentKeyId(), properties.getCurrentSignatureSecret());
        if (StringUtils.hasText(properties.getPreviousSignatureSecret())) {
            verificationSecrets.put(normalizeKeyId(properties.getPreviousKeyId()), properties.getPreviousSignatureSecret());
        }
    }

    public String currentTimestamp() {
        return String.valueOf(Instant.now().getEpochSecond());
    }

    public String currentKeyId() {
        return normalizeKeyId(properties.getCurrentKeyId());
    }

    public String sign(String method, String path, String timestamp) {
        return signWithSecret(properties.getCurrentSignatureSecret(), method, path, timestamp);
    }

    private String signWithSecret(String secret, String method, String path, String timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String payload = normalize(method) + "\n" + normalizePath(path) + "\n" + normalize(timestamp);
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign internal service request", ex);
        }
    }

    public boolean verify(String serviceName, String keyId, String method, String path, String timestamp, String signature) {
        if (!StringUtils.hasText(serviceName)
                || !StringUtils.hasText(timestamp)
                || !StringUtils.hasText(signature)
                || !isAllowedService(serviceName)
                || isTimestampExpired(timestamp)) {
            return false;
        }
        String expectedSecret = verificationSecrets.get(normalizeKeyId(keyId));
        if (StringUtils.hasText(expectedSecret)) {
            return constantTimeEquals(signWithSecret(expectedSecret, method, path, timestamp), signature);
        }
        return verificationSecrets.values().stream()
                .filter(StringUtils::hasText)
                .anyMatch(secret -> constantTimeEquals(signWithSecret(secret, method, path, timestamp), signature));
    }

    private boolean isAllowedService(String serviceName) {
        return Arrays.stream(properties.getAllowedServices()).anyMatch(serviceName::equals);
    }

    private boolean isTimestampExpired(String timestamp) {
        try {
            long requestEpochSecond = Long.parseLong(timestamp);
            long delta = Math.abs(Instant.now().getEpochSecond() - requestEpochSecond);
            return delta > properties.getMaxSkewSeconds();
        } catch (NumberFormatException ex) {
            return true;
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = actual.getBytes(StandardCharsets.UTF_8);
        if (expectedBytes.length != actualBytes.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < expectedBytes.length; i++) {
            diff |= expectedBytes[i] ^ actualBytes[i];
        }
        return diff == 0;
    }

    private String normalize(String value) {
        return value == null ? "" : value;
    }

    private String normalizeKeyId(String value) {
        return StringUtils.hasText(value) ? value : "current";
    }

    private String normalizePath(String path) {
        if (!StringUtils.hasText(path)) {
            return "/";
        }
        int queryIndex = path.indexOf('?');
        return queryIndex >= 0 ? path.substring(0, queryIndex) : path;
    }
}
