package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.security.RotatingJwtProperties;
import com.cloudbrain.common.security.RotatingJwtService;
import com.cloudbrain.config.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Date;
import java.util.Map;

@Service
public class JwtTokenService {

    private final AuthProperties properties;
    private final RotatingJwtService rotatingJwtService;

    public JwtTokenService(AuthProperties properties) {
        this.properties = properties;
        this.rotatingJwtService = new RotatingJwtService(properties);
    }

    public String createPatientToken(Long patientId, String username) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getJwtExpireSeconds());
        return Jwts.builder()
                .header().keyId(rotatingJwtService.currentKeyId()).and()
                .subject(String.valueOf(patientId))
                .claims(Map.of(
                        "username", username,
                        "role", "PATIENT"
                ))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(rotatingJwtService.currentSigningKey())
                .compact();
    }

    public String createDoctorToken(Long doctorAccountId, String username, String roleId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getJwtExpireSeconds());
        return Jwts.builder()
                .header().keyId(rotatingJwtService.currentKeyId()).and()
                .subject(String.valueOf(doctorAccountId))
                .claims(Map.of(
                        "username", username,
                        "role", "DOCTOR_USER",
                        "roleId", roleId
                ))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(rotatingJwtService.currentSigningKey())
                .compact();
    }

    public String createAdminToken(Long adminAccountId, String username, String roleId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getJwtExpireSeconds());
        return Jwts.builder()
                .header().keyId(rotatingJwtService.currentKeyId()).and()
                .subject(String.valueOf(adminAccountId))
                .claims(Map.of(
                        "username", username,
                        "role", "ADMIN_USER",
                        "roleId", roleId
                ))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(rotatingJwtService.currentSigningKey())
                .compact();
    }

    public long expiresInSeconds() {
        return properties.getJwtExpireSeconds();
    }

    public PatientToken parsePatientToken(String token) {
        try {
            Claims claims = parseClaims(token);
            Object role = claims.get("role");
            if (!"PATIENT".equals(role)) {
                throw new BusinessException(403, "无患者端权限");
            }
            return new PatientToken(Long.valueOf(claims.getSubject()), claims.get("username", String.class));
        } catch (BusinessException exception) {
            throw exception;
        } catch (JwtException | IllegalArgumentException exception) {
            throw new BusinessException(401, "Token 无效或已过期");
        }
    }

    public DoctorToken parseDoctorToken(String token) {
        try {
            Claims claims = parseClaims(token);
            Object role = claims.get("role");
            if (!"DOCTOR_USER".equals(role)) {
                throw new BusinessException(403, "无医生端权限");
            }
            return new DoctorToken(
                    Long.valueOf(claims.getSubject()),
                    claims.get("username", String.class),
                    claims.get("roleId", String.class)
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (JwtException | IllegalArgumentException exception) {
            throw new BusinessException(401, "Token 无效或已过期");
        }
    }

    public AdminToken parseAdminToken(String token) {
        try {
            Claims claims = parseClaims(token);
            Object role = claims.get("role");
            if (!"ADMIN_USER".equals(role)) {
                throw new BusinessException(403, "无管理端权限");
            }
            return new AdminToken(
                    Long.valueOf(claims.getSubject()),
                    claims.get("username", String.class),
                    claims.get("roleId", String.class)
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (JwtException | IllegalArgumentException exception) {
            throw new BusinessException(401, "Token 无效或已过期");
        }
    }

    public Claims parseAnyToken(String token) {
        try {
            return parseClaims(token);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new BusinessException(401, "Token 无效或已过期");
        }
    }

    private Claims parseClaims(String token) {
        return rotatingJwtService.parseClaims(token);
    }

    public record PatientToken(Long patientId, String username) {
    }

    public record DoctorToken(Long doctorAccountId, String username, String roleId) {
    }

    public record AdminToken(Long adminAccountId, String username, String roleId) {
    }
}
