package com.cloudbrain.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * MD5 digest helper for non-credential data-integrity checks only.
 *
 * <p>MD5 is deliberately NOT used for password storage, token signing or
 * encryption. Passwords use BCrypt, tokens use HMAC-SHA256/JWT and sensitive
 * payloads use AES-GCM. This utility exists to support the training
 * requirement of integrity verification (tamper detection for exported or
 * transported data).</p>
 */
public final class DataIntegrityService {

    private DataIntegrityService() {
    }

    public static String md5Hex(String content) {
        if (content == null) {
            throw new IllegalArgumentException("content must not be null");
        }
        return md5Hex(content.getBytes(StandardCharsets.UTF_8));
    }

    public static String md5Hex(byte[] content) {
        if (content == null) {
            throw new IllegalArgumentException("content must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("MD5 algorithm unavailable", exception);
        }
    }

    public static boolean verifyMd5(String content, String expectedHex) {
        if (content == null || expectedHex == null) {
            return false;
        }
        String actual = md5Hex(content);
        byte[] actualBytes = actual.getBytes(StandardCharsets.US_ASCII);
        byte[] expectedBytes = expectedHex.trim().toLowerCase(java.util.Locale.ROOT)
                .getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actualBytes, expectedBytes);
    }
}
