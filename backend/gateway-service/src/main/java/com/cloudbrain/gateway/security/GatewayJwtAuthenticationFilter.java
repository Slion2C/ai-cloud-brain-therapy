package com.cloudbrain.gateway.security;

import com.cloudbrain.gateway.config.GatewayAuthProperties;
import com.cloudbrain.common.security.RotatingJwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class GatewayJwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String ROLE_PATIENT = "PATIENT";
    private static final String ROLE_DOCTOR = "DOCTOR_USER";
    private static final String ROLE_ADMIN = "ADMIN_USER";

    private final GatewayAuthProperties authProperties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final RotatingJwtService rotatingJwtService;

    public GatewayJwtAuthenticationFilter(GatewayAuthProperties authProperties) {
        this.authProperties = authProperties;
        this.rotatingJwtService = new RotatingJwtService(authProperties);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        if (HttpMethod.OPTIONS.equals(request.getMethod()) || !path.startsWith("/api/")) {
            return chain.filter(exchange);
        }

        if (isPublic(path)) {
            ServerHttpRequest.Builder publicBuilder = request.mutate();
            removeInternalHeaders(publicBuilder);
            addInternalSignatureHeaders(publicBuilder, request);
            return chain.filter(exchange.mutate().request(publicBuilder.build()).build());
        }

        String token = extractBearerToken(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        if (token == null) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        Claims claims;
        try {
            claims = rotatingJwtService.parseClaims(token);
        } catch (JwtException | IllegalArgumentException ex) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        String tokenRole = claims.get("role", String.class);
        String roleId = claims.get("roleId", String.class);
        if (!isPathAllowed(path, tokenRole, roleId)) {
            return reject(exchange, HttpStatus.FORBIDDEN);
        }

        ServerHttpRequest.Builder builder = request.mutate();
        builder.headers(headers -> {
            headers.remove("X-Auth-Subject");
            headers.remove("X-Auth-Role");
            headers.remove("X-Auth-Role-Id");
            headers.remove("X-Auth-Username");
        });
        removeInternalHeaders(builder);
        addHeader(builder, "X-Auth-Subject", claims.getSubject());
        addHeader(builder, "X-Auth-Role", tokenRole);
        addHeader(builder, "X-Auth-Role-Id", roleId);
        addHeader(builder, "X-Auth-Username", claims.get("username", String.class));
        addInternalSignatureHeaders(builder, request);

        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private boolean isPublic(String path) {
        return authProperties.getPublicPaths().stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    private String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private boolean isPathAllowed(String path, String tokenRole, String roleId) {
        if (ROLE_PATIENT.equals(tokenRole) && pathMatcher.match("/api/patient/training-consents/**", path)) {
            return true;
        }
        // 学生账号也是 DOCTOR_USER token，必须先按白名单收口，否则会命中后面所有"医生都可访问"的规则。
        if (hasDoctorRole(tokenRole, roleId, "student")) {
            return (pathMatcher.match("/api/training/**", path) && !pathMatcher.match("/api/training/teacher/**", path))
                    || isNotificationPath(path);
        }
        if (pathMatcher.match("/api/training/teacher/**", path)) {
            // 分阶段案例由门诊、检查、检验三方医生共同产生，三种临床角色都可以做教师。
            return hasDoctorRole(tokenRole, roleId, "doctor") || hasDoctorRole(tokenRole, roleId, "exam")
                    || hasDoctorRole(tokenRole, roleId, "lab");
        }
        if (pathMatcher.match("/api/training/**", path)) {
            return false;
        }
        if (pathMatcher.match("/api/body-markers/**", path) || pathMatcher.match("/api/body-anatomy/**", path)) {
            return ROLE_PATIENT.equals(tokenRole) || hasDoctorRole(tokenRole, roleId, "doctor");
        }
        if (pathMatcher.match("/api/admin/**", path)) {
            return ROLE_ADMIN.equals(tokenRole);
        }
        if (pathMatcher.match("/api/pharmacy/inventory/list", path)) {
            return ROLE_DOCTOR.equals(tokenRole) || hasDoctorRole(tokenRole, roleId, "pharmacy");
        }
        // 医生详情是预约页和各类工作台个人资料共用的专业资料读取接口。
        // 不能把 /api/doctor/{id} 限制成患者专用，否则医生、检查、检验和药房账号
        // 在个人中心加载关联医生资料时会被网关直接返回 403。
        if (isPatientReadableDoctorPath(path)) {
            return ROLE_PATIENT.equals(tokenRole)
                    || ROLE_ADMIN.equals(tokenRole)
                    || ROLE_DOCTOR.equals(tokenRole);
        }
        if (pathMatcher.match("/api/pharmacy/**", path)) {
            return hasDoctorRole(tokenRole, roleId, "pharmacy");
        }
        if (pathMatcher.match("/api/exam-order/attachments/**", path)) {
            return hasDoctorRole(tokenRole, roleId, "exam") || hasDoctorRole(tokenRole, roleId, "doctor");
        }
        if (pathMatcher.match("/api/exam-order/exam-doctor/**", path)) {
            return hasDoctorRole(tokenRole, roleId, "exam");
        }
        if (pathMatcher.match("/api/lab-order/lab-doctor/**", path)) {
            return hasDoctorRole(tokenRole, roleId, "lab");
        }
        if (isOutpatientDoctorPath(path)) {
            return hasDoctorRole(tokenRole, roleId, "doctor");
        }
        if (isDoctorAccountPath(path) || isDoctorDictionaryPath(path)) {
            return ROLE_DOCTOR.equals(tokenRole) || ROLE_ADMIN.equals(tokenRole);
        }
        if (isPatientPath(path)) {
            return ROLE_PATIENT.equals(tokenRole) || ROLE_ADMIN.equals(tokenRole);
        }
        if (isSharedClinicalReadPath(path) || isNotificationPath(path)) {
            return isAuthenticatedApplicationRole(tokenRole);
        }
        if (pathMatcher.match("/api/ai/function-call", path)) {
            return ROLE_DOCTOR.equals(tokenRole) || ROLE_ADMIN.equals(tokenRole);
        }
        return false;
    }

    private boolean isOutpatientDoctorPath(String path) {
        return pathMatcher.match("/api/registration/doctor/**", path)
                || pathMatcher.match("/api/consultation/**", path)
                || pathMatcher.match("/api/doctor/copilot/**", path)
                || pathMatcher.match("/api/exam-order/create", path)
                || pathMatcher.match("/api/exam-order/doctor/**", path)
                || pathMatcher.match("/api/lab-order/create", path)
                || pathMatcher.match("/api/lab-order/doctor/**", path)
                || pathMatcher.match("/api/prescription/check", path)
                || pathMatcher.match("/api/prescription/check/stream", path)
                || pathMatcher.match("/api/prescription/create", path)
                || pathMatcher.match("/api/prescription/generate", path)
                || pathMatcher.match("/api/prescription/doctor/**", path)
                || pathMatcher.match("/api/medical-record/generate", path)
                || pathMatcher.match("/api/medical-record/generate/stream", path)
                || pathMatcher.match("/api/medical-record/attribute", path)
                || pathMatcher.match("/api/medical-record/save", path)
                || pathMatcher.match("/api/medical-record/doctor/**", path);
    }

    private boolean isDoctorAccountPath(String path) {
        if (isPatientReadableDoctorPath(path)) {
            return false;
        }
        return pathMatcher.match("/api/doctor/**", path);
    }

    private boolean isPatientReadableDoctorPath(String path) {
        return pathMatcher.match("/api/doctor/list", path)
                || path.matches("^/api/doctor/\\d+$");
    }

    private boolean isDoctorDictionaryPath(String path) {
        return pathMatcher.match("/api/exam-item/**", path)
                || pathMatcher.match("/api/lab-item/**", path);
    }

    private boolean isPatientPath(String path) {
        return pathMatcher.match("/api/patient/**", path)
                || pathMatcher.match("/api/triage/**", path)
                || pathMatcher.match("/api/ai/consult/**", path)
                || pathMatcher.match("/api/registration/schedules", path)
                || pathMatcher.match("/api/registration/queue-estimate", path)
                || pathMatcher.match("/api/registration/create", path)
                || pathMatcher.match("/api/registration/detail/**", path)
                || pathMatcher.match("/api/registration/*/queue", path)
                || pathMatcher.match("/api/registration/*/check-in", path)
                || pathMatcher.match("/api/registration/*/reschedule", path)
                || pathMatcher.match("/api/registration/list", path)
                || pathMatcher.match("/api/registration/cancel", path)
                || isPatientReadableDoctorPath(path)
                || pathMatcher.match("/api/health-advice/**", path)
                || pathMatcher.match("/api/ai/health-advice/**", path)
                || pathMatcher.match("/api/ai/patient/**", path)
                || pathMatcher.match("/api/exam-result/mock-sync", path);
    }

    private boolean isSharedClinicalReadPath(String path) {
        return pathMatcher.match("/api/medical-record/list", path)
                || pathMatcher.match("/api/medical-record/detail/**", path)
                || pathMatcher.match("/api/prescription/list", path)
                || pathMatcher.match("/api/prescription/detail/**", path)
                || pathMatcher.match("/api/exam-result/list", path)
                || pathMatcher.match("/api/exam-result/detail/**", path)
                || pathMatcher.match("/api/exam-result/attachments", path)
                || pathMatcher.match("/api/lab-result/list", path)
                || pathMatcher.match("/api/lab-result/detail/**", path);
    }

    private boolean isNotificationPath(String path) {
        return pathMatcher.match("/api/notifications/**", path)
                || pathMatcher.match("/api/notifications", path);
    }

    private boolean isAuthenticatedApplicationRole(String tokenRole) {
        return ROLE_PATIENT.equals(tokenRole) || ROLE_DOCTOR.equals(tokenRole) || ROLE_ADMIN.equals(tokenRole);
    }

    private boolean hasDoctorRole(String tokenRole, String actualRoleId, String requiredRoleId) {
        return ROLE_DOCTOR.equals(tokenRole) && requiredRoleId.equals(actualRoleId);
    }

    private void removeInternalHeaders(ServerHttpRequest.Builder builder) {
        builder.headers(headers -> {
            headers.remove("X-Internal-Service");
            headers.remove("X-Internal-Key-Id");
            headers.remove("X-Internal-Timestamp");
            headers.remove("X-Internal-Signature");
        });
    }

    private void addInternalSignatureHeaders(ServerHttpRequest.Builder builder, ServerHttpRequest request) {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String path = request.getURI().getRawPath();
        String method = request.getMethod() == null ? "" : request.getMethod().name();
        builder.header("X-Internal-Service", authProperties.getInternalServiceName());
        builder.header("X-Internal-Key-Id", currentInternalKeyId());
        builder.header("X-Internal-Timestamp", timestamp);
        builder.header("X-Internal-Signature", sign(method, path, timestamp));
    }

    private String sign(String method, String path, String timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(authProperties.getCurrentInternalSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((method + "\n" + path + "\n" + timestamp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign internal gateway request", ex);
        }
    }

    private String currentInternalKeyId() {
        String keyId = authProperties.getCurrentInternalKeyId();
        return keyId == null || keyId.isBlank() ? "current" : keyId;
    }

    private void addHeader(ServerHttpRequest.Builder builder, String name, String value) {
        if (value != null && !value.isBlank()) {
            builder.header(name, value);
        }
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }
}
