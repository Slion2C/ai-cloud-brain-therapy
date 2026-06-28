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
        RestClient.Builder restClientBuilder = builder.clone()
                .baseUrl(baseUrl)
                .requestInterceptor(interceptor);
        var requestFactory = mtlsRequestFactoryProvider.createIfEnabled();
        if (requestFactory != null) {
            restClientBuilder.requestFactory(requestFactory);
        }
        return restClientBuilder.build();
    }
}
