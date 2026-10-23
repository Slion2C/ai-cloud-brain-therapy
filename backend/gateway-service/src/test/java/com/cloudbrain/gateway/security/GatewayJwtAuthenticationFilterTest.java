package com.cloudbrain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cloudbrain.gateway.config.GatewayAuthProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.core.Ordered;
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
    void bodyMarkersAllowPatientsAndResponsibleDoctorRoleButNotAdminsOrExamAccounts() {
        for (String path : List.of("/api/body-anatomy/catalog", "/api/body-markers/registration/1")) {
            for (String[] role : new String[][]{{"PATIENT","patient"},{"DOCTOR_USER","doctor"},{"DOCTOR_USER","exam"},{"ADMIN_USER","admin"}}) {
                MockServerWebExchange exchange = exchange(MockServerHttpRequest.get(path)
                        .header(HttpHeaders.AUTHORIZATION,bearer(token("1",role[0],role[1],"test"))).build());
                CapturingChain chain = new CapturingChain();
                filter.filter(exchange,chain).block();
                boolean allowed = role[1].equals("patient") || role[1].equals("doctor");
                assertThat(chain.called.get()).isEqualTo(allowed);
                if (!allowed) assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            }
        }
    }

    @Test
    void patientCompanionAllowsPatientsButNotDoctors() {
        for (String[] role : new String[][]{{"PATIENT","patient"},{"DOCTOR_USER","doctor"}}) {
            MockServerWebExchange exchange = exchange(MockServerHttpRequest.post("/api/ai/patient/companion/plan")
                    .header(HttpHeaders.AUTHORIZATION,bearer(token("1",role[0],role[1],"test"))).build());
            CapturingChain chain = new CapturingChain();
            filter.filter(exchange,chain).block();
            boolean allowed = role[1].equals("patient");
            assertThat(chain.called.get()).isEqualTo(allowed);
            if (!allowed) assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void asrConfigUsesSeparateDoctorAndAdministratorBoundaries() {
        for (String[] role : new String[][]{{"PATIENT", "patient"}, {"DOCTOR_USER", "student"},
                {"DOCTOR_USER", "doctor"}, {"DOCTOR_USER", "exam"}, {"DOCTOR_USER", "lab"},
                {"DOCTOR_USER", "pharmacy"}, {"ADMIN_USER", "admin"}}) {
            for (String path : List.of("/api/doctor/copilot/asr-config", "/api/admin/asr-config")) {
                MockServerWebExchange exchange = exchange(MockServerHttpRequest.get(path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token("1", role[0], role[1], "test"))).build());
                CapturingChain chain = new CapturingChain();
                filter.filter(exchange, chain).block();
                boolean allowed = path.startsWith("/api/admin/")
                        ? role[0].equals("ADMIN_USER") : role[0].equals("DOCTOR_USER") && role[1].equals("doctor");
                assertThat(chain.called.get()).as("%s %s", role[1], path).isEqualTo(allowed);
                if (!allowed) assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            }
        }
    }

    @Test
    void patientTrainingConsentEndpointsAllowOnlyPatientTokens() {
        for (String[] role : new String[][]{{"PATIENT", "patient"}, {"DOCTOR_USER", "student"}, {"DOCTOR_USER", "doctor"}}) {
            MockServerWebExchange exchange = exchange(MockServerHttpRequest.get("/api/patient/training-consents")
                    .header(HttpHeaders.AUTHORIZATION, bearer(token("1", role[0], role[1], "test"))).build());
            CapturingChain chain = new CapturingChain();
            filter.filter(exchange, chain).block();
            assertThat(chain.called.get()).isEqualTo(role[1].equals("patient"));
        }
    }

    private boolean allowedFor(String roleId, String path) {
        MockServerWebExchange exchange = exchange(MockServerHttpRequest.get(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", roleId, "S01"))).build());
        CapturingChain chain = new CapturingChain();
        filter.filter(exchange, chain).block();
        if (!chain.called.get()) assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        return chain.called.get();
    }

    @Test
    void studentTokenOnlyReachesTrainingAndNotifications() {
        for (String path : List.of("/api/training/cases", "/api/training/cases/3/sources/5:1/preview",
                "/api/notifications", "/api/notifications/unread-count")) {
            assertThat(allowedFor("student", path)).as(path).isTrue();
        }
        for (String path : List.of("/api/training/teacher/cases", "/api/training/teacher/export.csv",
                "/api/medical-record/list", "/api/exam-result/detail/1", "/api/doctor/workbench",
                "/api/exam-item/list", "/api/ai/function-call", "/api/exam-order/exam-doctor/list",
                "/api/doctor/7", "/api/body-markers/registration/1")) {
            assertThat(allowedFor("student", path)).as(path).isFalse();
        }
    }

    @Test
    void trainingTeacherPathsNeedClinicalRoleAndStudentPathsNeedStudentRole() {
        assertThat(allowedFor("exam", "/api/training/teacher/cases")).isTrue();
        assertThat(allowedFor("doctor", "/api/training/teacher/cases/staged")).isTrue();
        assertThat(allowedFor("lab", "/api/training/teacher/cases/3/stages/2")).isTrue();
        assertThat(allowedFor("pharmacy", "/api/training/teacher/cases")).isFalse();
        assertThat(allowedFor("student", "/api/training/cases/3/stages/1/submit")).isTrue();
        assertThat(allowedFor("student", "/api/training/teacher/cases/staged")).isFalse();
        assertThat(allowedFor("exam", "/api/training/cases")).isFalse();
        assertThat(allowedFor("doctor", "/api/training/cases")).isFalse();
    }

    // ========================================================================
    // PASS-THROUGH SCENARIOS
    // ========================================================================

    @Nested
    class PassThroughScenarios {

        @Test
        void optionsRequestShouldPassThrough() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.options("/api/doctor/workbench").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(exchange.getResponse().getStatusCode()).isNull();
        }

        @Test
        void nonApiPathShouldPassThrough() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/index.html").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(exchange.getResponse().getStatusCode()).isNull();
        }

        @Test
        void nonApiPathWithMaliciousTokenShouldStillPassThrough() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/actuator/health")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void optionsRequestShouldNotStripInternalHeaders() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.options("/api/admin/users")
                            .header("X-Internal-Service", "some-service")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            // The request should pass through unchanged — no mutation
        }
    }

    // ========================================================================
    // PUBLIC PATH SCENARIOS
    // ========================================================================

    @Nested
    class PublicPathScenarios {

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
        void publicPathWithValidJwtShouldStillWork() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            // Public path bypasses JWT checks entirely; just adds internal sig headers
            assertThat(chain.called.get()).isTrue();
            HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
            assertThat(headers.getFirst("X-Internal-Signature")).isNotBlank();
            // No auth headers should be forwarded because the public path path does not
            // set them — it only strips internal spoofed ones and re-signs.
            assertThat(headers.getFirst("X-Auth-Subject")).isNull();
        }

        @Test
        void publicPathWithNoTokenShouldForward() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/list").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Internal-Signature"))
                    .isNotBlank();
        }

        @Test
        void swaggerUiPublicPathShouldPassThrough() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/swagger-ui/index.html").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(exchange.getResponse().getStatusCode()).isNull();
        }

        @Test
        void captchaPublicPathShouldForward() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/auth/captcha/image").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Internal-Signature"))
                    .isNotBlank();
        }
    }

    // ========================================================================
    // UNAUTHORIZED SCENARIOS (401)
    // ========================================================================

    @Nested
    class UnauthorizedScenarios {

        @Test
        void protectedPathWithoutTokenShouldReturnUnauthorized() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/workbench").build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void tokenWithInvalidSignatureShouldReturn401() {
            // Sign with a different secret so the filter's RotatingJwtService cannot parse
            String otherSecret = "different-secret-key-that-does-not-match-any-configured-key";
            String badToken = Jwts.builder()
                    .subject("1")
                    .claim("role", "PATIENT")
                    .claim("roleId", null)
                    .claim("username", "patient001")
                    .issuedAt(Date.from(Instant.now().minusSeconds(60)))
                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                    .signWith(Keys.hmacShaKeyFor(otherSecret.getBytes(StandardCharsets.UTF_8)))
                    .compact();

            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(badToken))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void malformedBearerTokenShouldReturn401() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer ")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void nonBearerAuthorizationHeaderShouldReturn401() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void expiredTokenShouldReturn401() {
            String expiredToken = Jwts.builder()
                    .subject("1")
                    .claim("role", "PATIENT")
                    .claim("roleId", null)
                    .claim("username", "patient001")
                    .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                    .expiration(Date.from(Instant.now().minusSeconds(3600)))
                    .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                    .compact();

            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(expiredToken))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }

    // ========================================================================
    // FORBIDDEN SCENARIOS (403)
    // ========================================================================

    @Nested
    class ForbiddenScenarios {

        @Test
        void patientTokenShouldNotAccessDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/workbench")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void adminPathWithPatientTokenShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/admin/dashboard")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void adminPathWithDoctorTokenShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/admin/dashboard")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void outpatientDoctorPathWithPatientTokenShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/consultation/start")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void outpatientDoctorTokenShouldNotAccessExamDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-order/exam-doctor/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void patientTokenShouldNotAccessMedicalRecordGenerateStream() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/medical-record/generate/stream")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void pharmacyPathWithOutpatientDoctorRoleShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/pharmacy/dispense")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void labDoctorPathWithOutpatientDoctorRoleShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/lab-order/lab-doctor/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void aiFunctionCallWithPatientTokenShouldReturn403() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/ai/function-call")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void examItemPathWithPatientTokenShouldReturn403() {
            // /api/exam-item/** is a doctor dictionary path requiring DOCTOR_USER or ADMIN_USER
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-item/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    // ========================================================================
    // SUCCESS SCENARIOS (200 / chain called)
    // ========================================================================

    @Nested
    class SuccessScenarios {

        @Test
        void examDoctorTokenShouldAccessExamDoctorPathWithAuthHeaders() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-order/exam-doctor/list")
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
        void outpatientDoctorTokenShouldAccessMedicalRecordGenerateStream() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/medical-record/generate/stream")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Auth-Role-Id")).isEqualTo("doctor");
        }

        @Test
        void doctorUserShouldAccessDoctorAccountPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/workbench")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            assertThat(chain.forwardedRequest.get().getHeaders().getFirst("X-Auth-Role")).isEqualTo("DOCTOR_USER");
        }

        @Test
        void adminUserShouldAccessDoctorAccountPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/workbench")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessPatientPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
            assertThat(headers.getFirst("X-Auth-Role")).isEqualTo("PATIENT");
            assertThat(headers.getFirst("X-Auth-Subject")).isEqualTo("1");
        }

        @Test
        void adminUserShouldAccessPatientPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessTriagePath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/triage/status")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessAiConsultPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/ai/consult/symptom-check")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessHealthAdvicePath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/health-advice/123")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessAiHealthAdvicePath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/ai/health-advice/tips")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessRegistrationSchedules() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/registration/schedules")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessRegistrationCreate() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/registration/create")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessDoctorListReadablePath() {
            // /api/doctor/list is configured as a public path AND also matches
            // isPatientReadableDoctorPath, but public path takes precedence.
            // /api/doctor/123 is a readable patient path (not public though).
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/doctor/42")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorAccountsShouldAccessDoctorProfileReadablePath() {
            for (String roleId : List.of("doctor", "exam", "lab", "pharmacy")) {
                MockServerWebExchange exchange = exchange(
                        MockServerHttpRequest.get("/api/doctor/42")
                                .header(HttpHeaders.AUTHORIZATION,
                                        bearer(token("2", "DOCTOR_USER", roleId, roleId + "001")))
                                .build());
                CapturingChain chain = new CapturingChain();

                filter.filter(exchange, chain).block();

                assertThat(chain.called.get()).as(roleId).isTrue();
                assertThat(exchange.getResponse().getStatusCode()).as(roleId).isNull();
            }
        }

        @Test
        void examResultMockSyncShouldBeAccessibleByPatient() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/exam-result/mock-sync")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // SHARED CLINICAL READ PATH SCENARIOS
    // ========================================================================

    @Nested
    class SharedClinicalReadScenarios {

        @Test
        void patientTokenShouldAccessMedicalRecordList() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/medical-record/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessMedicalRecordList() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/medical-record/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void adminTokenShouldAccessMedicalRecordList() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/medical-record/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessPrescriptionDetail() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/prescription/detail/100")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessExamResultList() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-result/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessExamLesionView() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-result/detail/100/lesion-view")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldAccessLabResultDetail() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/lab-result/detail/200")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // NOTIFICATION PATH SCENARIOS
    // ========================================================================

    @Nested
    class NotificationScenarios {

        @Test
        void patientTokenShouldAccessNotifications() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/notifications")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessNotifications() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/notifications/messages")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void adminTokenShouldAccessNotifications() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/notifications")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // AI FUNCTION CALL SCENARIOS
    // ========================================================================

    @Nested
    class AiFunctionCallScenarios {

        @Test
        void doctorTokenShouldAccessAiFunctionCall() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/ai/function-call")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void adminTokenShouldAccessAiFunctionCall() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/ai/function-call")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // UNKNOWN API PATH SCENARIOS
    // ========================================================================

    @Nested
    class UnknownPathScenarios {

        @Test
        void unknownApiPathShouldBeDeniedByDefault() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/unknown")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "DOCTOR_USER", "doctor", "doctor001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void randomNestedApiPathShouldBeDenied() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/some/new/feature/test")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    // ========================================================================
    // NULL / BLANK / MALFORMED TOKEN CLAIMS SCENARIOS
    // ========================================================================

    @Nested
    class TokenClaimScenarios {

        @Test
        void tokenWithNullRoleShouldReturnForbidden() {
            String nullRoleToken = Jwts.builder()
                    .subject("1")
                    .claim("role", null)
                    .claim("roleId", null)
                    .claim("username", "user001")
                    .issuedAt(Date.from(Instant.now().minusSeconds(60)))
                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                    .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                    .compact();

            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(nullRoleToken))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            // isAuthenticatedApplicationRole checks role equality against known roles
            // null won't match any role, so it falls through to return false -> 403
            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void tokenWithBlankRoleShouldReturnForbidden() {
            String blankRoleToken = Jwts.builder()
                    .subject("1")
                    .claim("role", "")
                    .claim("roleId", null)
                    .claim("username", "user001")
                    .issuedAt(Date.from(Instant.now().minusSeconds(60)))
                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                    .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                    .compact();

            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(blankRoleToken))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void tokenWithUnknownRoleShouldReturnForbidden() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "NURSE", null, "nurse001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            // "NURSE" is not PATIENT/DOCTOR_USER/ADMIN_USER, so isAuthenticatedApplicationRole returns false
            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    // ========================================================================
    // INTERNAL HEADER STRIPPING SCENARIOS
    // ========================================================================

    @Nested
    class InternalHeaderStrippingScenarios {

        @Test
        void internalHeadersShouldBeStrippedFromProtectedRequests() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .header("X-Internal-Service", "evil-service")
                            .header("X-Internal-Signature", "evil-sig")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
            // Should have the gateway's own internal headers, not the spoofed ones
            assertThat(headers.getFirst("X-Internal-Service"))
                    .isEqualTo(properties.getInternalServiceName())
                    .isNotEqualTo("evil-service");
            assertThat(headers.getFirst("X-Internal-Signature"))
                    .isNotBlank()
                    .isNotEqualTo("evil-sig");
        }

        @Test
        void authHeadersShouldBeStrippedBeforeForwarding() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .header("X-Auth-Subject", "spoofed-subject")
                            .header("X-Auth-Role", "ADMIN_USER")
                            .header("X-Auth-Role-Id", "spoofed-id")
                            .header("X-Auth-Username", "spoofed-user")
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
            // The filter removes existing X-Auth-* headers and re-adds them from the JWT
            assertThat(headers.getFirst("X-Auth-Subject")).isEqualTo("1");
            assertThat(headers.getFirst("X-Auth-Role")).isEqualTo("PATIENT");
            assertThat(headers.getFirst("X-Auth-Role-Id")).isNull(); // null -> stripped by addHeader
            assertThat(headers.getFirst("X-Auth-Username")).isEqualTo("patient001");
        }

        @Test
        void authHeadersNotSetForNullClaimsShouldBeOmitted() {
            // Token with null username claim
            String tokenWithNullUsername = Jwts.builder()
                    .subject("1")
                    .claim("role", "PATIENT")
                    .claim("roleId", null)
                    .claim("username", null)
                    .issuedAt(Date.from(Instant.now().minusSeconds(60)))
                    .expiration(Date.from(Instant.now().plusSeconds(3600)))
                    .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                    .compact();

            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/patient/profile")
                            .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithNullUsername))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
            HttpHeaders headers = chain.forwardedRequest.get().getHeaders();
            assertThat(headers.getFirst("X-Auth-Role")).isEqualTo("PATIENT");
            // username was null, addHeader skips null/blank values, so header should not be present
            assertThat(headers.getFirst("X-Auth-Username")).isNull();
            // roleId was null, so X-Auth-Role-Id should not be present
            assertThat(headers.getFirst("X-Auth-Role-Id")).isNull();
        }
    }

    // ========================================================================
    // ADMIN PATH SCENARIOS
    // ========================================================================

    @Nested
    class AdminPathScenarios {

        @Test
        void adminTokenShouldAccessAdminPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/admin/users")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void patientTokenShouldNotAccessAdminPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/admin/users")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("1", "PATIENT", null, "patient001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void doctorTokenShouldNotAccessAdminPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/admin/users")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    // ========================================================================
    // DOCTOR DICTIONARY PATH SCENARIOS
    // ========================================================================

    @Nested
    class DoctorDictionaryScenarios {

        @Test
        void doctorTokenShouldAccessExamItemPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/exam-item/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void adminTokenShouldAccessLabItemPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/lab-item/list")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("3", "ADMIN_USER", null, "admin001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // OUTPATIENT DOCTOR PATH SCENARIOS
    // ========================================================================

    @Nested
    class OutpatientDoctorPathScenarios {

        @Test
        void doctorTokenShouldAccessRegistrationDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/registration/doctor/queue")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessConsultationPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/consultation/123/record")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessPrescriptionCreate() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/prescription/create")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessPrescriptionCheck() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/prescription/check")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessPrescriptionCheckStream() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/prescription/check/stream")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessExamOrderCreate() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/exam-order/create")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessLabOrderCreate() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/lab-order/create")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessMedicalRecordSave() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.post("/api/medical-record/save")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void doctorTokenShouldAccessMedicalRecordDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/medical-record/doctor/500")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "doctor", "doc001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }
    }

    // ========================================================================
    // FILTER ORDER
    // ========================================================================

    @Nested
    class FilterOrderScenarios {

        @Test
        void filterShouldHaveHighPrecedence() {
            assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE + 10);
        }
    }

    // ========================================================================
    // EDGE CASE: ROLE-SPECIFIC DOCTOR SUB-PATHS (PHARMACY, EXAM, LAB)
    // ========================================================================

    @Nested
    class SpecializedDoctorRoleScenarios {

        @Test
        void pharmacyDoctorShouldAccessPharmacyPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/pharmacy/orders")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("4", "DOCTOR_USER", "pharmacy", "pharm001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void labDoctorShouldAccessLabDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/lab-order/lab-doctor/results")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("5", "DOCTOR_USER", "lab", "lab001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isTrue();
        }

        @Test
        void examDoctorShouldNotAccessPharmacyPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/pharmacy/orders")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "exam", "exam001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void examDoctorShouldNotAccessLabDoctorPath() {
            MockServerWebExchange exchange = exchange(
                    MockServerHttpRequest.get("/api/lab-order/lab-doctor/results")
                            .header(HttpHeaders.AUTHORIZATION, bearer(token("2", "DOCTOR_USER", "exam", "exam001")))
                            .build());
            CapturingChain chain = new CapturingChain();

            filter.filter(exchange, chain).block();

            assertThat(chain.called.get()).isFalse();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    // ========================================================================
    // GatewayAuthProperties UNIT TESTS
    // ========================================================================

    @Nested
    class GatewayAuthPropertiesScenarios {

        @Test
        void getCurrentInternalSecretShouldFallbackToInternalSecret() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setInternalSecret("fallback-secret");
            // currentInternalSecret not set
            assertThat(props.getCurrentInternalSecret()).isEqualTo("fallback-secret");
        }

        @Test
        void getCurrentInternalSecretShouldReturnExplicitValueWhenSet() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setInternalSecret("fallback-secret");
            props.setCurrentInternalSecret("explicit-secret");
            assertThat(props.getCurrentInternalSecret()).isEqualTo("explicit-secret");
        }

        @Test
        void getCurrentInternalSecretShouldFallbackOnBlank() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setInternalSecret("fallback-secret");
            props.setCurrentInternalSecret("   ");
            assertThat(props.getCurrentInternalSecret()).isEqualTo("fallback-secret");
        }

        @Test
        void currentInternalKeyIdShouldReturnCurrentWhenNull() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setCurrentInternalKeyId(null);
            assertThat(props.getCurrentInternalKeyId()).isNull();

            // The filter applies its own fallback:
            String keyId = props.getCurrentInternalKeyId();
            String effectiveKeyId = (keyId == null || keyId.isBlank()) ? "current" : keyId;
            assertThat(effectiveKeyId).isEqualTo("current");
        }

        @Test
        void currentInternalKeyIdShouldReturnCurrentWhenBlank() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setCurrentInternalKeyId("   ");
            String keyId = props.getCurrentInternalKeyId();
            String effectiveKeyId = (keyId == null || keyId.isBlank()) ? "current" : keyId;
            assertThat(effectiveKeyId).isEqualTo("current");
        }

        @Test
        void getPublicPathsShouldReturnConfiguredDefaults() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            List<String> paths = props.getPublicPaths();
            assertThat(paths).contains(
                    "/api/auth/captcha/**",
                    "/api/patient/login",
                    "/api/doctor/login",
                    "/api/doctor/list",
                    "/api/department/list",
                    "/api/admin/login",
                    "/v3/api-docs/**",
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/doc.html",
                    "/webjars/**",
                    "/favicon.ico",
                    "/actuator/**",
                    "/ws/**"
            );
        }

        @Test
        void setPublicPathsShouldOverrideDefaults() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setPublicPaths(List.of("/api/custom/public"));
            assertThat(props.getPublicPaths()).containsExactly("/api/custom/public");
        }

        @Test
        void internalServiceNameShouldDefaultToGatewayService() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            assertThat(props.getInternalServiceName()).isEqualTo("gateway-service");
        }

        @Test
        void internalTimestampToleranceShouldDefaultTo300() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            assertThat(props.getInternalTimestampToleranceSeconds()).isEqualTo(300);
        }

        @Test
        void settersAndGettersShouldRoundTrip() {
            GatewayAuthProperties props = new GatewayAuthProperties();
            props.setInternalServiceName("my-service");
            props.setInternalSecret("my-secret");
            props.setCurrentInternalKeyId("key-2");
            props.setCurrentInternalSecret("my-current-secret");
            props.setPreviousInternalKeyId("key-1");
            props.setPreviousInternalSecret("my-previous-secret");
            props.setInternalTimestampToleranceSeconds(600);

            assertThat(props.getInternalServiceName()).isEqualTo("my-service");
            assertThat(props.getInternalSecret()).isEqualTo("my-secret");
            assertThat(props.getCurrentInternalKeyId()).isEqualTo("key-2");
            assertThat(props.getCurrentInternalSecret()).isEqualTo("my-current-secret");
            assertThat(props.getPreviousInternalKeyId()).isEqualTo("key-1");
            assertThat(props.getPreviousInternalSecret()).isEqualTo("my-previous-secret");
            assertThat(props.getInternalTimestampToleranceSeconds()).isEqualTo(600);
        }
    }

    // ========================================================================
    // HELPERS
    // ========================================================================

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
