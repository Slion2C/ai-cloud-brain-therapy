package com.cloudbrain.common.internal;

import org.springframework.web.client.RestClient;

public class InternalRestClientFactory {

    private final RestClient.Builder builder;
    private final InternalRequestInterceptor interceptor;
    private final InternalMtlsRequestFactoryProvider mtlsRequestFactoryProvider;

    public InternalRestClientFactory(RestClient.Builder builder,
                                     InternalRequestInterceptor interceptor,
                                     InternalMtlsRequestFactoryProvider mtlsRequestFactoryProvider) {
        this.builder = builder;
        this.interceptor = interceptor;
        this.mtlsRequestFactoryProvider = mtlsRequestFactoryProvider;
    }

    public RestClient create(String baseUrl) {
        return create(baseUrl,0);
    }

    public RestClient create(String baseUrl,int readTimeoutSeconds) {
        RestClient.Builder restClientBuilder = builder.clone()
                .baseUrl(baseUrl)
                .requestInterceptor(interceptor);
        var requestFactory = readTimeoutSeconds>0 ? mtlsRequestFactoryProvider.createIfEnabled(readTimeoutSeconds) : mtlsRequestFactoryProvider.createIfEnabled();
        if (requestFactory != null) {
            restClientBuilder.requestFactory(requestFactory);
        } else if (readTimeoutSeconds>0) {
            var aiFactory=new org.springframework.http.client.SimpleClientHttpRequestFactory();
            aiFactory.setConnectTimeout(10000);
            aiFactory.setReadTimeout(readTimeoutSeconds*1000);
            restClientBuilder.requestFactory(aiFactory);
        }
        return restClientBuilder.build();
    }
}
