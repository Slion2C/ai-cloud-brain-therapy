package com.cloudbrain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cloudbrain.gateway.config.GatewayAuthProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

class GatewayJwtAuthenticationFilterTest {

    private static final String JWT_SECRET = "cloudbrain-demo-jwt-secret-key-please-change-in-production-2026";

    private GatewayJwtAuthenticationFilter filter;
    private GatewayAuthProperties properties;

    @BeforeEach
    void setUp() {
        properties = new GatewayAuthProperties();
        properties.setJwtSecret(JWT_SECRET);
        filter = new GatewayJwtAuthenticationFilter(properties);
    }

    @Test
    void publicPathShouldForwardAndStripSpoofedInternalHeaders() {
        MockServerWebExchange exchange = exchange(
                MockServerHttpRequest.post("/api/doctor/login")
                        .header("X-Internal-Service", "spoofed")
                        .header("X-Internal-Signature", "spoofed")
                        .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isTrue();
        assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Internal-Service"))
                .isEqualTo(properties.getInternalServiceName());
        assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Internal-Signature"))
                .isNotBlank()
                .isNotEqualTo("spoofed");
        assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Internal-Key-Id"))
                .isEqualTo("current");
    }

    @Test
    void protectedPathWithoutTokenShouldReturnUnauthorized() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/doctor/workbench").build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void patientTokenShouldNotAccessDoctorPath() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/doctor/workbench")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void examDoctorTokenShouldAccessExamDoctorPathWithAuthHeaders() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/exam-order/exam-doctor/list")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "exam", "exam001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isTrue();
        HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
        assertThat(headers.getFirst("X-Auth-Subject")).isEqualTo("2");
        assertThat(headers.getFirst("X-Auth-Role")).isEqualTo("DOCTOR_USER");
        assertThat(headers.getFirst("X-Auth-Role-Id")).isEqualTo("exam");
        assertThat(headers.getFirst("X-Auth-Username")).isEqualTo("exam001");
        assertThat(headers.getFirst("X-Internal-Signature")).isNotBlank();
        assertThat(headers.getFirst("X-Internal-Key-Id")).isEqualTo("current");
    }

    @Test
    void outpatientDoctorTokenShouldNotAccessExamDoctorPath() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/exam-order/exam-doctor/list")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void outpatientDoctorTokenShouldAccessMedicalRecordGenerateStream() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.post("/api/medical-record/generate/stream")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isTrue();
        assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Auth-Role-Id")).isEqualTo("doctor");
    }

    @Test
    void patientTokenShouldNotAccessMedicalRecordGenerateStream() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.post("/api/medical-record/generate/stream")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unknownApiPathShouldBeDeniedByDefault() {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/unknown")
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                .build());
        CapturingChain chain = new CapturingChain();

        filter.filter(exchange, chain).block();

        assertThat(chain.called.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private MockServerWebExchange exchange(MockServerHttpRequest request) {
        return MockServerWebExchange.from(request);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String token(String subject, String role, String roleId, String username) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(subject)
                .claim("role", role)
                .claim("roleId", roleId)
                .claim("username", username)
                .issuedAt(Date.from(now.minusSeconds(60)))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private static final class CapturingChain implements GatewayFilterChain {
        private final AtomicBoolean called = new AtomicBoolean(false);
        private final AtomicReference<ServerHttpRequest> forwardedRequest = new AtomicReference<>();

        @Override
        public Mono<Void> filter(ServerWebExchange exchange) {
            called.set(true);
            forwardedRequest.set(exchange.getRequest());
            return Mono.empty();
        }
    }
}
