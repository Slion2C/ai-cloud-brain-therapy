package com.cloudbrain.common.internal;

import java.io.IOException;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

public class InternalRequestInterceptor implements ClientHttpRequestInterceptor {

    private final InternalServiceProperties properties;
    private final InternalSignatureService signatureService;

    public InternalRequestInterceptor(InternalServiceProperties properties,
                                      InternalSignatureService signatureService) {
        this.properties = properties;
        this.signatureService = signatureService;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request,
                                        byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        String timestamp = signatureService.currentTimestamp();
        String method = request.getMethod().name();
        String path = request.getURI().getRawPath();
        request.getHeaders().set(InternalSignatureService.HEADER_SERVICE, properties.getServiceName());
        request.getHeaders().set(InternalSignatureService.HEADER_KEY_ID, signatureService.currentKeyId());
        request.getHeaders().set(InternalSignatureService.HEADER_TIMESTAMP, timestamp);
        request.getHeaders().set(InternalSignatureService.HEADER_SIGNATURE, signatureService.sign(method, path, timestamp));
        return execution.execute(request, body);
    }
}
