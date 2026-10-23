package com.cloudbrain.common.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InternalSignatureAuthenticationFilterTest {

    @Mock
    private InternalServiceProperties properties;
    @Mock
    private InternalSignatureService signatureService;
    @Mock
    private HttpServletRequest request;
    @Mock
    private HttpServletResponse response;
    @Mock
    private FilterChain filterChain;

    private InternalSignatureAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new InternalSignatureAuthenticationFilter(properties, signatureService);
    }

    // ======== 正常场景 ========

    @Test
    void disabledSkipsVerification() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(false);

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(signatureService);
    }

    @Test
    void nonInternalPathSkipsVerification() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(true);
        when(request.getRequestURI()).thenReturn("/api/public/health");

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(signatureService);
    }

    @Test
    void internalPathWithValidSignaturePasses() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(true);
        when(request.getRequestURI()).thenReturn("/internal/api/data");
        when(request.getMethod()).thenReturn("GET");
        when(request.getHeader(InternalSignatureService.HEADER_SERVICE)).thenReturn("auth-service");
        when(request.getHeader(InternalSignatureService.HEADER_KEY_ID)).thenReturn("v1");
        when(request.getHeader(InternalSignatureService.HEADER_TIMESTAMP)).thenReturn("1234567890");
        when(request.getHeader(InternalSignatureService.HEADER_SIGNATURE)).thenReturn("valid-signature");
        when(signatureService.verify("auth-service", "v1", "GET", "/internal/api/data", "1234567890", "valid-signature"))
                .thenReturn(true);

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    // ======== 异常场景 ========

    @Test
    void invalidSignatureReturns403() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(true);
        when(request.getRequestURI()).thenReturn("/internal/api/data");
        when(request.getMethod()).thenReturn("POST");
        when(request.getHeader(InternalSignatureService.HEADER_SERVICE)).thenReturn("auth-service");
        when(request.getHeader(InternalSignatureService.HEADER_KEY_ID)).thenReturn("v1");
        when(request.getHeader(InternalSignatureService.HEADER_TIMESTAMP)).thenReturn("1234567890");
        when(request.getHeader(InternalSignatureService.HEADER_SIGNATURE)).thenReturn("bad-signature");
        when(signatureService.verify("auth-service", "v1", "POST", "/internal/api/data", "1234567890", "bad-signature"))
                .thenReturn(false);

        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        when(response.getWriter()).thenReturn(printWriter);

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(403);
        verify(response).setContentType("application/json");
        verify(filterChain, never()).doFilter(request, response);
        assertThat(stringWriter.toString()).contains("code").contains("403");
    }

    @Test
    void nullHeadersReturns403() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(true);
        when(request.getRequestURI()).thenReturn("/internal/api/data");
        // All headers return null, so verify receives null args
        when(signatureService.verify(null, null, null, "/internal/api/data", null, null))
                .thenReturn(false);

        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        when(response.getWriter()).thenReturn(printWriter);

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(403);
        verify(filterChain, never()).doFilter(request, response);
    }

    // ======== 边界场景 ========

    @Test
    void internalPathExactSlashWithBadSignature() throws ServletException, IOException {
        when(properties.isEnabled()).thenReturn(true);
        when(request.getRequestURI()).thenReturn("/internal/");
        when(request.getMethod()).thenReturn("GET");
        when(request.getHeader(InternalSignatureService.HEADER_SERVICE)).thenReturn(null);
        when(request.getHeader(InternalSignatureService.HEADER_KEY_ID)).thenReturn(null);
        when(request.getHeader(InternalSignatureService.HEADER_TIMESTAMP)).thenReturn(null);
        when(request.getHeader(InternalSignatureService.HEADER_SIGNATURE)).thenReturn(null);
        when(signatureService.verify(null, null, "GET", "/internal/", null, null))
                .thenReturn(false);

        StringWriter sw = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(sw));

        filter.doFilterInternal(request, response, filterChain);

        verify(response).setStatus(403);
        verify(filterChain, never()).doFilter(request, response);
    }
}
