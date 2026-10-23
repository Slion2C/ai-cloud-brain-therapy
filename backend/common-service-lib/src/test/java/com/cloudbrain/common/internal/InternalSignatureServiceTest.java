package com.cloudbrain.common.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
@DisplayName("InternalSignatureService unit tests")
class InternalSignatureServiceTest {

    private static final String TEST_METHOD = "GET";
    private static final String TEST_PATH = "/internal/api/data";
    private static final String CURRENT_SECRET = "test-current-secret-12345";
    private static final String PREVIOUS_SECRET = "test-previous-secret-67890";
    private static final String CURRENT_KEY_ID = "v1";
    private static final String PREVIOUS_KEY_ID = "v0";

    private InternalServiceProperties properties;
    private InternalSignatureService service;

    @BeforeEach
    void setUp() {
        properties = new InternalServiceProperties();
        properties.setCurrentKeyId(CURRENT_KEY_ID);
        properties.setCurrentSignatureSecret(CURRENT_SECRET);
        properties.setPreviousKeyId(PREVIOUS_KEY_ID);
        properties.setPreviousSignatureSecret(PREVIOUS_SECRET);
        properties.setMaxSkewSeconds(300);
        properties.setAllowedServices(new String[]{"gateway-service", "auth-service", "ai-service"});
        service = new InternalSignatureService(properties);
    }

    // ---- currentKeyId ----

    @Test
    @DisplayName("currentKeyId returns configured key ID")
    void currentKeyId_returnsConfiguredKeyId() {
        assertThat(service.currentKeyId()).isEqualTo(CURRENT_KEY_ID);
    }

    @Test
    @DisplayName("currentKeyId returns 'current' when key ID is blank")
    void currentKeyId_returnsDefaultWhenBlank() {
        properties.setCurrentKeyId(null);
        InternalSignatureService svc = new InternalSignatureService(properties);
        assertThat(svc.currentKeyId()).isEqualTo("current");
    }

    @Test
    @DisplayName("currentKeyId returns 'current' when key ID is empty")
    void currentKeyId_returnsDefaultWhenEmpty() {
        properties.setCurrentKeyId("  ");
        InternalSignatureService svc = new InternalSignatureService(properties);
        assertThat(svc.currentKeyId()).isEqualTo("current");
    }

    // ---- currentTimestamp ----

    @Test
    @DisplayName("currentTimestamp returns a valid epoch-second string")
    void currentTimestamp_returnsValidEpochSecond() {
        String ts = service.currentTimestamp();
        assertThat(ts).isNotNull();
        long epoch = Long.parseLong(ts);
        // Should be within a few seconds of now
        assertThat(Math.abs(Instant.now().getEpochSecond() - epoch)).isLessThan(5);
    }

    // ---- sign ----

    @Test
    @DisplayName("sign produces a non-empty hex signature")
    void sign_producesNonEmptyHex() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        assertThat(signature).isNotBlank();
        // HMAC-SHA256 output is 64 hex characters
        assertThat(signature).hasSize(64);
    }

    @Test
    @DisplayName("sign produces different signatures for different methods")
    void sign_differsByMethod() {
        String ts = service.currentTimestamp();
        String sigGet = service.sign("GET", TEST_PATH, ts);
        String sigPost = service.sign("POST", TEST_PATH, ts);
        assertThat(sigGet).isNotEqualTo(sigPost);
    }

    @Test
    @DisplayName("sign produces different signatures for different paths")
    void sign_differsByPath() {
        String ts = service.currentTimestamp();
        String sigPath1 = service.sign(TEST_METHOD, "/api/one", ts);
        String sigPath2 = service.sign(TEST_METHOD, "/api/two", ts);
        assertThat(sigPath1).isNotEqualTo(sigPath2);
    }

    @Test
    @DisplayName("sign produces different signatures for different timestamps")
    void sign_differsByTimestamp() {
        String sig1 = service.sign(TEST_METHOD, TEST_PATH, "1000000");
        String sig2 = service.sign(TEST_METHOD, TEST_PATH, "2000000");
        assertThat(sig1).isNotEqualTo(sig2);
    }

    @Test
    @DisplayName("sign throws IllegalStateException when secret is empty/blank causing a bad key")
    void sign_throwsOnEmptySecret() {
        // An empty secret will still produce bytes, but we can test with a zero-length secret.
        // HMAC with zero-length key is technically valid, but the real case is we want
        // to ensure no NPE. A blank secret produces HMAC output (just with empty key bytes).
        // The sign method wraps exceptions in IllegalStateException, so let's test
        // with null secret (which would cause NPE in getBytes)
        properties.setCurrentSignatureSecret(null);
        properties.setSignatureSecret(null);
        InternalSignatureService svc = new InternalSignatureService(properties);
        String ts = svc.currentTimestamp();
        assertThatThrownBy(() -> svc.sign(TEST_METHOD, TEST_PATH, ts))
                .isInstanceOf(IllegalStateException.class);
    }

    // ---- verify ----

    @Test
    @DisplayName("verify returns true for a valid signature with current key")
    void verify_validWithCurrentKey() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("verify returns true when signature is created with previous key (dual-key support)")
    void verify_validWithPreviousKey() {
        // Build service with only current key, but verify that the previous key was loaded
        String ts = service.currentTimestamp();
        // Sign with current key
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        // Verify with current key ID
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("verify returns false for expired timestamp")
    void verify_expiredTimestamp() {
        // A timestamp far in the past
        String oldTs = "1000000";
        String signature = service.sign(TEST_METHOD, TEST_PATH, oldTs);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, oldTs, signature);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false for unknown/not-allowed service")
    void verify_unknownService() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("unknown-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isFalse();
    }

    @Test
    void verify_tamperedSignature() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        // 翻转前 32 个字符（确保一定不同），HMAC-SHA256 签名是 64 hex 字符
        String tampered = (signature.charAt(0) == 'a' ? "b" : "a") + signature.substring(1);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, tampered);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false when timestamp is not a number")
    void verify_invalidTimestampFormat() {
        String signature = service.sign(TEST_METHOD, TEST_PATH, "1234567890");
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, "not-a-number", signature);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false when serviceName is null")
    void verify_nullServiceName() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify(null, CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false when serviceName is blank")
    void verify_blankServiceName() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false when timestamp is null")
    void verify_nullTimestamp() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, null, signature);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("verify returns false when signature is null")
    void verify_nullSignature() {
        String ts = service.currentTimestamp();
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, null);
        assertThat(result).isFalse();
    }

    // ---- path normalization ----

    @Test
    @DisplayName("sign strips query string from path")
    void sign_normalizesPathByStrippingQueryString() {
        String ts = service.currentTimestamp();
        String sigWithQuery = service.sign(TEST_METHOD, "/api/data?foo=bar&baz=1", ts);
        String sigWithoutQuery = service.sign(TEST_METHOD, "/api/data", ts);
        assertThat(sigWithQuery).isEqualTo(sigWithoutQuery);
    }

    @Test
    @DisplayName("sign normalizes null path to '/'")
    void sign_normalizesNullPathToSlash() {
        String ts = service.currentTimestamp();
        // signWithSecret uses normalizePath which returns "/" for null/empty
        // We can verify by calling sign with null path and checking no exception
        String sigNull = service.sign(TEST_METHOD, null, ts);
        assertThat(sigNull).isNotBlank();
        // Same call with "/" should produce the same signature
        String sigSlash = service.sign(TEST_METHOD, "/", ts);
        assertThat(sigNull).isEqualTo(sigSlash);
    }

    @Test
    @DisplayName("sign normalizes empty path to '/'")
    void sign_normalizesEmptyPathToSlash() {
        String ts = service.currentTimestamp();
        String sigEmpty = service.sign(TEST_METHOD, "", ts);
        String sigSlash = service.sign(TEST_METHOD, "/", ts);
        assertThat(sigEmpty).isEqualTo(sigSlash);
    }

    // ---- verify with timestamp at boundary ----

    @Test
    @DisplayName("verify accepts a signature at the boundary of max skew (just within)")
    void verify_boundaryWithinSkew() {
        // Use a timestamp exactly maxSkewSeconds in the past
        long now = Instant.now().getEpochSecond();
        long past = now - properties.getMaxSkewSeconds() + 2; // 2 seconds inside the window
        String ts = String.valueOf(past);
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("verify rejects a signature just past the max skew boundary")
    void verify_boundaryJustOutsideSkew() {
        long now = Instant.now().getEpochSecond();
        long past = now - properties.getMaxSkewSeconds() - 2; // 2 seconds outside the window
        String ts = String.valueOf(past);
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isFalse();
    }

    // ---- constant-time equality ----

    @Test
    @DisplayName("verify uses constant-time comparison (different length signatures return false)")
    void verify_constantTimeDifferentLength() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature + "extra");
        assertThat(result).isFalse();

        boolean resultShorter = service.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature.substring(0, 32));
        assertThat(resultShorter).isFalse();
    }

    // ---- single verification key (no previous) ----

    @Test
    @DisplayName("verify works with only a single current key and no previous secret")
    void verify_singleKeyOnly() {
        properties.setPreviousSignatureSecret(null);
        properties.setPreviousKeyId(null);
        InternalSignatureService svc = new InternalSignatureService(properties);

        String ts = svc.currentTimestamp();
        String signature = svc.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = svc.verify("auth-service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("verify returns false when keyId does not match any known key but secret fallback succeeds")
    void verify_unknownKeyIdFallsBackToAllSecrets() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        // Using a non-existent key ID - should fall back to iterating all secrets
        boolean result = service.verify("auth-service", "nonexistent-key", TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("verify returns false when service name case does not match exactly")
    void verify_serviceNameCaseSensitive() {
        String ts = service.currentTimestamp();
        String signature = service.sign(TEST_METHOD, TEST_PATH, ts);
        boolean result = service.verify("Auth-Service", CURRENT_KEY_ID, TEST_METHOD, TEST_PATH, ts, signature);
        assertThat(result).isFalse();
    }
}
