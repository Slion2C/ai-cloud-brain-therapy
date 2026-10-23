package com.cloudbrain.common.internal;

import java.io.FileInputStream;
import java.security.KeyStore;
import javax.net.ssl.SSLContext;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
import org.apache.hc.core5.ssl.SSLContexts;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.util.StringUtils;

public class InternalMtlsRequestFactoryProvider {

    private final InternalMtlsProperties properties;

    public InternalMtlsRequestFactoryProvider(InternalMtlsProperties properties) {
        this.properties = properties;
    }

    public ClientHttpRequestFactory createIfEnabled() {
        return createIfEnabled(0);
    }

    public ClientHttpRequestFactory createIfEnabled(int readTimeoutSeconds) {
        if (!properties.isEnabled()) {
            return null;
        }
        validate();
        try {
            KeyStore keyStore = loadStore(
                    properties.getKeyStore(),
                    properties.getKeyStorePassword(),
                    properties.getKeyStoreType()
            );
            KeyStore trustStore = loadStore(
                    properties.getTrustStore(),
                    properties.getTrustStorePassword(),
                    properties.getTrustStoreType()
            );
            SSLContext sslContext = SSLContexts.custom()
                    .loadKeyMaterial(keyStore, properties.getKeyStorePassword().toCharArray())
                    .loadTrustMaterial(trustStore, null)
                    .build();
            SSLConnectionSocketFactory socketFactory = new SSLConnectionSocketFactory(sslContext);
            PoolingHttpClientConnectionManager connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                    .setSSLSocketFactory(socketFactory)
                    .build();
            var builder=HttpClients.custom().setConnectionManager(connectionManager);
            if(readTimeoutSeconds>0) builder.setDefaultRequestConfig(org.apache.hc.client5.http.config.RequestConfig.custom()
                    .setConnectionRequestTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(10))
                    .setResponseTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(readTimeoutSeconds)).build());
            HttpClient httpClient = builder.build();
            return new HttpComponentsClientHttpRequestFactory(httpClient);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create mTLS internal RestClient request factory", exception);
        }
    }

    private void validate() {
        if (!StringUtils.hasText(properties.getKeyStore())
                || !StringUtils.hasText(properties.getKeyStorePassword())
                || !StringUtils.hasText(properties.getTrustStore())
                || !StringUtils.hasText(properties.getTrustStorePassword())) {
            throw new IllegalStateException("mTLS is enabled but keystore or truststore configuration is incomplete");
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
