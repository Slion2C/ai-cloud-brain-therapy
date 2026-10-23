package com.cloudbrain.common.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InternalRequestInterceptorTest {

    @Mock
    private InternalServiceProperties properties;
    @Mock
    private InternalSignatureService signatureService;
    @Mock
    private HttpRequest request;
    @Mock
    private ClientHttpRequestExecution execution;
    @Mock
    private ClientHttpResponse response;

    @Captor
    private ArgumentCaptor<HttpRequest> requestCaptor;

    private InternalRequestInterceptor interceptor;
    private HttpHeaders headers;

    private static final String SERVICE_NAME = "auth-service";
    private static final String KEY_ID = "v1";
    private static final String TIMESTAMP = "1234567890";
    private static final String SIGNATURE = "a".repeat(64);

    @BeforeEach
    void setUp() throws Exception {
        headers = new HttpHeaders();
        when(request.getHeaders()).thenReturn(headers);
        when(request.getMethod()).thenReturn(HttpMethod.GET);
        when(request.getURI()).thenReturn(URI.create("/internal/api/data"));
        when(execution.execute(any(HttpRequest.class), any(byte[].class))).thenReturn(response);
        when(properties.getServiceName()).thenReturn(SERVICE_NAME);
        when(signatureService.currentTimestamp()).thenReturn(TIMESTAMP);
        when(signatureService.currentKeyId()).thenReturn(KEY_ID);

        interceptor = new InternalRequestInterceptor(properties, signatureService);
    }

    @Test
    void addsServiceHeader() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        interceptor.intercept(request, new byte[0], execution);
        assertThat(headers.getFirst(InternalSignatureService.HEADER_SERVICE)).isEqualTo(SERVICE_NAME);
    }

    @Test
    void addsKeyIdHeader() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        interceptor.intercept(request, new byte[0], execution);
        assertThat(headers.getFirst(InternalSignatureService.HEADER_KEY_ID)).isEqualTo(KEY_ID);
    }

    @Test
    void addsTimestampHeader() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        interceptor.intercept(request, new byte[0], execution);
        assertThat(headers.getFirst(InternalSignatureService.HEADER_TIMESTAMP)).isEqualTo(TIMESTAMP);
    }

    @Test
    void addsSignatureHeader() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        interceptor.intercept(request, new byte[0], execution);
        assertThat(headers.getFirst(InternalSignatureService.HEADER_SIGNATURE)).isEqualTo(SIGNATURE);
    }

    @Test
    void setsAllFourHeaders() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        interceptor.intercept(request, new byte[0], execution);

        assertThat(headers)
                .containsEntry(InternalSignatureService.HEADER_SERVICE, java.util.List.of(SERVICE_NAME))
                .containsEntry(InternalSignatureService.HEADER_KEY_ID, java.util.List.of(KEY_ID))
                .containsEntry(InternalSignatureService.HEADER_TIMESTAMP, java.util.List.of(TIMESTAMP))
                .containsEntry(InternalSignatureService.HEADER_SIGNATURE, java.util.List.of(SIGNATURE));
    }

    @Test
    void callsSignWithCorrectParams() throws Exception {
        when(request.getMethod()).thenReturn(HttpMethod.POST);
        when(request.getURI()).thenReturn(URI.create("/internal/api/users"));
        when(signatureService.sign("POST", "/internal/api/users", TIMESTAMP)).thenReturn(SIGNATURE);

        interceptor.intercept(request, new byte[0], execution);

        verify(signatureService).sign("POST", "/internal/api/users", TIMESTAMP);
    }

    @Test
    void forwardsToExecution() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        byte[] body = "{\"key\":\"value\"}".getBytes();
        interceptor.intercept(request, body, execution);
        verify(execution).execute(requestCaptor.capture(), eq(body));
        assertThat(requestCaptor.getValue()).isSameAs(request);
    }

    @Test
    void usesRawPath() throws Exception {
        when(request.getURI()).thenReturn(URI.create("/internal/api/users?page=1"));
        when(signatureService.sign("GET", "/internal/api/users", TIMESTAMP)).thenReturn(SIGNATURE);

        interceptor.intercept(request, new byte[0], execution);

        verify(signatureService).sign("GET", "/internal/api/users", TIMESTAMP);
    }

    @Test
    void returnsExecutionResponse() throws Exception {
        when(signatureService.sign("GET", "/internal/api/data", TIMESTAMP)).thenReturn(SIGNATURE);
        ClientHttpResponse result = interceptor.intercept(request, new byte[0], execution);
        assertThat(result).isSameAs(response);
    }
}
