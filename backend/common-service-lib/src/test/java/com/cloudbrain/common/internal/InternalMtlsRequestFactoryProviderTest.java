package com.cloudbrain.common.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * JUnit 5 测试 — 覆盖 InternalMtlsRequestFactoryProvider
 * 正常、异常、边界三种场景
 *
 * 注意：validate() 按顺序短路检查（keyStore → keyStorePassword → trustStore → trustStorePassword），
 * 所以每个测试只 stub 实际会被调用的前 N 个 getter。
 */
@ExtendWith(MockitoExtension.class)
class InternalMtlsRequestFactoryProviderTest {

    @Mock
    private InternalMtlsProperties properties;

    private InternalMtlsRequestFactoryProvider provider;

    @BeforeEach
    void setUp() {
        provider = new InternalMtlsRequestFactoryProvider(properties);
    }

    @Test
    void createIfEnabled_disabledReturnsNull() {
        when(properties.isEnabled()).thenReturn(false);
        assertThat(provider.createIfEnabled()).isNull();
    }

    @Test
    void createIfEnabled_enabledButMissingKeyStore() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getKeyStore()).thenReturn(null);  // 第一个 null → 立即抛出

        assertThatThrownBy(() -> provider.createIfEnabled())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mTLS is enabled");
    }

    @Test
    void createIfEnabled_enabledButMissingKeyStorePassword() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getKeyStore()).thenReturn("/path/to/keystore.p12");
        when(properties.getKeyStorePassword()).thenReturn(null);  // 第二个 null → 抛出

        assertThatThrownBy(() -> provider.createIfEnabled())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mTLS is enabled");
    }

    @Test
    void createIfEnabled_enabledButMissingTrustStore() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getKeyStore()).thenReturn("/path/to/keystore.p12");
        when(properties.getKeyStorePassword()).thenReturn("password");
        when(properties.getTrustStore()).thenReturn(null);  // 第三个 null → 抛出

        assertThatThrownBy(() -> provider.createIfEnabled())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mTLS is enabled");
    }

    @Test
    void createIfEnabled_enabledButMissingTrustStorePassword() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getKeyStore()).thenReturn("/path/to/keystore.p12");
        when(properties.getKeyStorePassword()).thenReturn("password");
        when(properties.getTrustStore()).thenReturn("/path/to/truststore.p12");
        when(properties.getTrustStorePassword()).thenReturn(null);  // 第四个 null → 抛出

        assertThatThrownBy(() -> provider.createIfEnabled())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mTLS is enabled");
    }

    @Test
    void createIfEnabled_enabledButBlankKeyStorePassword() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getKeyStore()).thenReturn("/path/to/keystore.p12");
        when(properties.getKeyStorePassword()).thenReturn("  ");  // StringUtils.hasText("  ") = false → 抛出

        assertThatThrownBy(() -> provider.createIfEnabled())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mTLS is enabled");
    }
}
