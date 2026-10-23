package com.cloudbrain.common.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

public class InternalSignatureAuthenticationFilter extends OncePerRequestFilter {

    private final InternalServiceProperties properties;
    private final InternalSignatureService signatureService;

    public InternalSignatureAuthenticationFilter(InternalServiceProperties properties,
                                                 InternalSignatureService signatureService) {
        this.properties = properties;
        this.signatureService = signatureService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!properties.isEnabled() || !request.getRequestURI().startsWith("/internal/")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean valid = signatureService.verify(
                request.getHeader(InternalSignatureService.HEADER_SERVICE),
                request.getHeader(InternalSignatureService.HEADER_KEY_ID),
                request.getMethod(),
                request.getRequestURI(),
                request.getHeader(InternalSignatureService.HEADER_TIMESTAMP),
                request.getHeader(InternalSignatureService.HEADER_SIGNATURE)
        );
        if (!valid) {
            writeForbidden(response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void writeForbidden(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":403,\"message\":\"非法内部服务调用\",\"data\":null}");
    }
}
