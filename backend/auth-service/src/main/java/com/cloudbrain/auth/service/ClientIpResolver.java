package com.cloudbrain.auth.service;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Resolves the client IP used for rate limiting. The gateway appends the last
 * hop to X-Forwarded-For, so only the last entry is trusted; earlier hops are
 * client-controlled and must not be used to bypass limits.
 */
public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] hops = forwarded.split(",");
            return hops[hops.length - 1].strip();
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }
}
