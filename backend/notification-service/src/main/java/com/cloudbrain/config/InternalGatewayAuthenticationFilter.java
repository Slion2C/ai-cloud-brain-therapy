package com.cloudbrain.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class InternalGatewayAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER_SERVICE = "X-Internal-Service";
    private static final String HEADER_TIMESTAMP = "X-Internal-Timestamp";
    private static final String HEADER_SIGNATURE = "X-Internal-Signature";

    private final InternalGatewayAuthProperties properties;

    public InternalGatewayAuthenticationFilter(InternalGatewayAuthProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!properties.isEnabled() || isLocalInfrastructureRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String service = request.getHeader(HEADER_SERVICE);
        String timestamp = request.getHeader(HEADER_TIMESTAMP);
        String signature = request.getHeader(HEADER_SIGNATURE);
        if (!properties.getTrustedServiceName().equals(service)
                || timestamp == null
                || signature == null
                || isTimestampExpired(timestamp)
                || !signature.equals(expectedSignature(request, timestamp))) {
            writeForbidden(response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isLocalInfrastructureRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || path.startsWith("/internal")
                || path.startsWith("/actuator")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/doc.html")
                || path.startsWith("/webjars")
                || path.startsWith("/favicon.ico")
                || path.startsWith("/ws");
    }

    private boolean isTimestampExpired(String timestamp) {
        try {
            long requestEpochSecond = Long.parseLong(timestamp);
            long delta = Math.abs(Instant.now().getEpochSecond() - requestEpochSecond);
            return delta > properties.getTimestampToleranceSeconds();
        } catch (NumberFormatException ex) {
            return true;
        }
    }

    private String expectedSignature(HttpServletRequest request, String timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getSharedSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String rawPath = request.getRequestURI();
            String payload = request.getMethod() + "\n" + rawPath + "\n" + timestamp;
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to verify internal gateway request", ex);
        }
    }

    private void writeForbidden(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":403,\"message\":\"非法服务调用来源\",\"data\":null}");
    }
}
