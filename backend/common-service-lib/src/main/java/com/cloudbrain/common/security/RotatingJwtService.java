package com.cloudbrain.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.SecretKey;
import org.springframework.util.StringUtils;

public class RotatingJwtService {

    private final RotatingJwtProperties properties;
    private final SecretKey currentKey;
    private final Map<String, SecretKey> verificationKeys = new LinkedHashMap<>();

    public RotatingJwtService(RotatingJwtProperties properties) {
        this.properties = properties;
        this.currentKey = toKey(properties.getCurrentSecret());
        verificationKeys.put(normalizeKeyId(properties.getCurrentKeyId()), currentKey);
        if (StringUtils.hasText(properties.getPreviousSecret())) {
            verificationKeys.put(normalizeKeyId(properties.getPreviousKeyId()), toKey(properties.getPreviousSecret()));
        }
    }

    public SecretKey currentSigningKey() {
        return currentKey;
    }

    public String currentKeyId() {
        return normalizeKeyId(properties.getCurrentKeyId());
    }

    public Claims parseClaims(String token) {
        JwtException lastException = null;
        for (SecretKey key : verificationKeys.values()) {
            try {
                return Jwts.parser()
                        .verifyWith(key)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();
            } catch (JwtException exception) {
                lastException = exception;
            }
        }
        if (lastException != null) {
            throw lastException;
        }
        throw new JwtException("No JWT verification key configured");
    }

    private SecretKey toKey(String secret) {
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("JWT secret must not be blank");
        }
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    private String normalizeKeyId(String keyId) {
        return StringUtils.hasText(keyId) ? keyId : "current";
    }
}
