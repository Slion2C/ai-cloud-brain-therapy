package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JUnit 5 测试 — 覆盖 JWT Token 的创建与解析全流程
 * 正常、异常、边界三种场景
 */
class JwtTokenServiceTest {

    private static final String JWT_SECRET = "test-jwt-secret-key-at-least-32-bytes-long-for-hmac";

    private JwtTokenService jwtTokenService;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties();
        properties.setJwtSecret(JWT_SECRET);
        jwtTokenService = new JwtTokenService(properties);
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 患者 Token
    // ──────────────────────────────────────────────

    @Test
    void createAndParsePatientToken() {
        String token = jwtTokenService.createPatientToken(100L, "patient01");

        assertThat(token).isNotNull().isNotBlank();
        // 标准 JWT 由三个点分隔的 Base64 段组成
        assertThat(token.split("\\.")).hasSize(3);

        JwtTokenService.PatientToken parsed = jwtTokenService.parsePatientToken(token);
        assertThat(parsed.patientId()).isEqualTo(100L);
        assertThat(parsed.username()).isEqualTo("patient01");
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 医生 Token
    // ──────────────────────────────────────────────

    @Test
    void createAndParseDoctorToken() {
        String token = jwtTokenService.createDoctorToken(200L, "doctor01", "ROLE_DOCTOR");

        JwtTokenService.DoctorToken parsed = jwtTokenService.parseDoctorToken(token);
        assertThat(parsed.doctorAccountId()).isEqualTo(200L);
        assertThat(parsed.username()).isEqualTo("doctor01");
        assertThat(parsed.roleId()).isEqualTo("ROLE_DOCTOR");
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 管理员 Token
    // ──────────────────────────────────────────────

    @Test
    void createAndParseAdminToken() {
        String token = jwtTokenService.createAdminToken(300L, "admin01", "ROLE_ADMIN");

        JwtTokenService.AdminToken parsed = jwtTokenService.parseAdminToken(token);
        assertThat(parsed.adminAccountId()).isEqualTo(300L);
        assertThat(parsed.username()).isEqualTo("admin01");
        assertThat(parsed.roleId()).isEqualTo("ROLE_ADMIN");
    }

    // ──────────────────────────────────────────────
    // 正常场景 — 通用解析
    // ──────────────────────────────────────────────

    @Test
    void parseAnyTokenWithValidToken() {
        String token = jwtTokenService.createAdminToken(1L, "admin", "ADMIN");
        Claims claims = jwtTokenService.parseAnyToken(token);

        assertThat(claims.getSubject()).isEqualTo("1");
        assertThat(claims.get("username")).isEqualTo("admin");
        assertThat(claims.get("role")).isEqualTo("ADMIN_USER");
    }

    @Test
    void expiresInSecondsReturnsConfiguredValue() {
        long expiresIn = jwtTokenService.expiresInSeconds();
        // 默认 7200 秒（2 小时）
        assertThat(expiresIn).isEqualTo(7200);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void parsePatientTokenWithWrongRoleThrows403() {
        String doctorToken = jwtTokenService.createDoctorToken(1L, "doc", "ROLE");

        assertThatThrownBy(() -> jwtTokenService.parsePatientToken(doctorToken))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无患者端权限");
    }

    @Test
    void parseDoctorTokenWithWrongRoleThrows403() {
        String patientToken = jwtTokenService.createPatientToken(1L, "pat");

        assertThatThrownBy(() -> jwtTokenService.parseDoctorToken(patientToken))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无医生端权限");
    }

    @Test
    void parseAdminTokenWithWrongRoleThrows403() {
        String patientToken = jwtTokenService.createPatientToken(1L, "pat");

        assertThatThrownBy(() -> jwtTokenService.parseAdminToken(patientToken))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无管理端权限");
    }

    @Test
    void parseInvalidTokenThrows401() {
        assertThatThrownBy(() -> jwtTokenService.parseAnyToken("invalid.jwt.token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token 无效或已过期");
    }

    @Test
    void parseMalformedTokenThrows401() {
        assertThatThrownBy(() -> jwtTokenService.parseAnyToken("not-a-jwt"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token 无效或已过期");
    }

    @Test
    void parseEmptyTokenThrows401() {
        assertThatThrownBy(() -> jwtTokenService.parseAnyToken(""))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token 无效或已过期");
    }

    @Test
    void parsePatientTokenWithAdminRoleThrows403() {
        String adminToken = jwtTokenService.createAdminToken(1L, "admin", "ROLE");

        assertThatThrownBy(() -> jwtTokenService.parsePatientToken(adminToken))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无患者端权限");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void createPatientTokenWithMinId() {
        String token = jwtTokenService.createPatientToken(0L, "zero-id");
        JwtTokenService.PatientToken parsed = jwtTokenService.parsePatientToken(token);

        assertThat(parsed.patientId()).isZero();
    }

    @Test
    void createPatientTokenWithNegativeId() {
        String token = jwtTokenService.createPatientToken(-1L, "negative");
        JwtTokenService.PatientToken parsed = jwtTokenService.parsePatientToken(token);

        assertThat(parsed.patientId()).isEqualTo(-1L);
    }

    @Test
    void createPatientTokenWithMaxLongId() {
        String token = jwtTokenService.createPatientToken(Long.MAX_VALUE, "max-long");
        JwtTokenService.PatientToken parsed = jwtTokenService.parsePatientToken(token);

        assertThat(parsed.patientId()).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void createTokenWithEmptyUsername() {
        String token = jwtTokenService.createAdminToken(1L, "", "");
        JwtTokenService.AdminToken parsed = jwtTokenService.parseAdminToken(token);

        assertThat(parsed.adminAccountId()).isEqualTo(1L);
        assertThat(parsed.username()).isEqualTo("");
    }

    @Test
    void parseAnyTokenWithDoctorToken() {
        String doctorToken = jwtTokenService.createDoctorToken(10L, "doctor", "ROLE_A");
        Claims claims = jwtTokenService.parseAnyToken(doctorToken);

        assertThat(claims.get("role")).isEqualTo("DOCTOR_USER");
    }
}
