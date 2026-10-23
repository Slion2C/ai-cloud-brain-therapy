package com.cloudbrain.gateway.config;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import java.io.FileInputStream;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.TrustManagerFactory;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import reactor.netty.http.client.HttpClient;

@Configuration
public class GatewayMtlsHttpClientConfig {

    @Bean
    HttpClientCustomizer gatewayMtlsHttpClientCustomizer(GatewayMtlsProperties properties) {
        return httpClient -> {
            if (!properties.isEnabled()) {
                return httpClient;
            }
            return httpClient.secure(sslSpec -> sslSpec.sslContext(buildSslContext(properties)));
        };
    }

    private SslContext buildSslContext(GatewayMtlsProperties properties) {
        validate(properties);
        try {
            KeyStore keyStore = loadStore(
                    properties.getKeyStore(),
                    properties.getKeyStorePassword(),
                    properties.getKeyStoreType()
            );
            KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManagerFactory.init(keyStore, properties.getKeyStorePassword().toCharArray());

            KeyStore trustStore = loadStore(
                    properties.getTrustStore(),
                    properties.getTrustStorePassword(),
                    properties.getTrustStoreType()
            );
            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);

            return SslContextBuilder.forClient()
                    .keyManager(keyManagerFactory)
                    .trustManager(trustManagerFactory)
                    .build();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create Gateway mTLS HttpClient SSL context", exception);
        }
    }

    private void validate(GatewayMtlsProperties properties) {
        if (!StringUtils.hasText(properties.getKeyStore())
                || !StringUtils.hasText(properties.getKeyStorePassword())
                || !StringUtils.hasText(properties.getTrustStore())
                || !StringUtils.hasText(properties.getTrustStorePassword())) {
            throw new IllegalStateException("Gateway mTLS is enabled but keystore or truststore configuration is incomplete");
        }
    }

    private KeyStore loadStore(String location, String password, String type) throws Exception {
        KeyStore keyStore = KeyStore.getInstance(StringUtils.hasText(type) ? type : "PKCS12");
        try (FileInputStream inputStream = new FileInputStream(location)) {
            keyStore.load(inputStream, password.toCharArray());
        }
        return keyStore;
    }
}
