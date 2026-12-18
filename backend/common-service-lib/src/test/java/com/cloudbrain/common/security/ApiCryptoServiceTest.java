package com.cloudbrain.common.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiCryptoServiceTest {

    @Test
    void encryptsAndDecryptsAuthenticatedPayload() {
        ApiCryptoService crypto = new ApiCryptoService("unit-test-api-secret");
        String plain = "{\"username\":\"patient001\",\"password\":\"S3cret!\"}";
        String encrypted = crypto.encrypt(plain);
        assertThat(encrypted).isNotEqualTo(plain).doesNotContain("patient001");
        assertThat(crypto.decrypt(encrypted)).isEqualTo(plain);
    }

    @Test
    void usesFreshRandomIvForEachEncryption() {
        ApiCryptoService crypto = new ApiCryptoService("unit-test-api-secret");
        String first = crypto.encrypt("same-content");
        String second = crypto.encrypt("same-content");
        assertThat(first).isNotEqualTo(second);
        assertThat(crypto.decrypt(first)).isEqualTo("same-content");
        assertThat(crypto.decrypt(second)).isEqualTo("same-content");
    }

    @Test
    void rejectsTamperedCiphertextAndWrongKey() {
        ApiCryptoService crypto = new ApiCryptoService("unit-test-api-secret");
        String encrypted = crypto.encrypt("{\"ok\":true}");
        String tampered = encrypted.substring(0, encrypted.length() - 4) + "AAAA";
        assertThatThrownBy(() -> crypto.decrypt(tampered)).isInstanceOf(IllegalArgumentException.class);

        ApiCryptoService other = new ApiCryptoService("another-secret");
        assertThatThrownBy(() -> other.decrypt(encrypted)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBlankSecretAndBlankPayload() {
        assertThatThrownBy(() -> new ApiCryptoService(" ")).isInstanceOf(IllegalArgumentException.class);
        ApiCryptoService crypto = new ApiCryptoService("unit-test-api-secret");
        assertThatThrownBy(() -> crypto.decrypt("")).isInstanceOf(IllegalArgumentException.class);
    }
}
