package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JUnit 5 测试 — 覆盖 AES 加密/解密全流程
 * 正常、异常、边界三种场景
 *
 * 注意：auth-service 本身不引入 common-service-lib 编译依赖，
 *       通过 RotatingJwtService 内部调用 HMAC 时需保证 jwtSecret 非空。
 */
class AesCryptoServiceTest {

    private AesCryptoService service;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties();
        properties.setAesSecret("test-aes-secret-key-32bytes-long!!");
        // JwtTokenService 构造函数也会调用，确保 jwtSecret 不为空以防 RotatingJwtService 初始化失败
        properties.setJwtSecret("dummy-jwt-secret-for-init");
        service = new AesCryptoService(properties);
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void encryptThenDecryptReturnsOriginal() {
        String plainText = "hello-world-123";
        String encrypted = service.encrypt(plainText);
        String decrypted = service.decrypt(encrypted);

        assertThat(encrypted).isNotNull().isNotBlank();
        assertThat(encrypted).isNotEqualTo(plainText);
        assertThat(decrypted).isEqualTo(plainText);
    }

    @Test
    void encryptProducesDifferentCipherTextEachTime() {
        String plainText = "same-text";
        String encrypted1 = service.encrypt(plainText);
        String encrypted2 = service.encrypt(plainText);

        // GCM 模式使用随机 IV，每次加密结果应不同
        assertThat(encrypted1).isNotEqualTo(encrypted2);
        // 但解密后都能还原
        assertThat(service.decrypt(encrypted1)).isEqualTo(plainText);
        assertThat(service.decrypt(encrypted2)).isEqualTo(plainText);
    }

    @Test
    void encryptChineseCharacters() {
        String plainText = "你好，世界！测试AES加密";
        String encrypted = service.encrypt(plainText);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo(plainText);
    }

    @Test
    void encryptSpecialCharacters() {
        String plainText = "!@#$%^&*()_+-=[]{}|;':\",./<>?~`";
        String encrypted = service.encrypt(plainText);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo(plainText);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void decryptInvalidBase64ThrowsException() {
        assertThatThrownBy(() -> service.decrypt("not-valid-base64!!!"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("密码解密失败");
    }

    @Test
    void decryptTruncatedCipherTextThrowsException() {
        // 加密一个字符串后截断它
        String encrypted = service.encrypt("some-text");
        String truncated = encrypted.substring(0, encrypted.length() / 2);

        assertThatThrownBy(() -> service.decrypt(truncated))
                .isInstanceOf(BusinessException.class)
                .hasMessage("密码解密失败");
    }

    @Test
    void decryptEmptyStringThrowsException() {
        assertThatThrownBy(() -> service.decrypt(""))
                .isInstanceOf(BusinessException.class)
                .hasMessage("密码解密失败");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void encryptEmptyString() {
        String plainText = "";
        String encrypted = service.encrypt(plainText);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo("");
    }

    @Test
    void encryptVeryLongText() {
        // 长文本（约 10KB）
        String longText = "a".repeat(10_240);
        String encrypted = service.encrypt(longText);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo(longText);
        assertThat(decrypted.length()).isEqualTo(10_240);
    }

    @Test
    void encryptSingleCharacter() {
        String plainText = "x";
        String encrypted = service.encrypt(plainText);
        String decrypted = service.decrypt(encrypted);

        assertThat(decrypted).isEqualTo("x");
    }
}
