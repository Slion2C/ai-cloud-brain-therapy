package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory login failure limiter keyed by scope + account + client IP.
 *
 * <p>Five failed attempts inside a ten-minute window lock that key for ten minutes.
 * The pilot runs one auth-service instance, so a local map is sufficient; a shared
 * store would be required if auth-service is scaled horizontally.</p>
 */
@Service
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(10);
    static final Duration LOCK = Duration.ofMinutes(10);
    private static final int CLEANUP_THRESHOLD = 10_000;
    static final String LOCKED_MESSAGE = "登录失败次数过多，请稍后再试";

    private final Clock clock;
    private final ConcurrentMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    public void checkAllowed(String scope, String username, String clientIp) {
        String key = key(scope, username, clientIp);
        AttemptState state = attempts.get(key);
        if (state == null) {
            return;
        }
        Instant now = clock.instant();
        synchronized (state) {
            if (state.lockedUntil != null) {
                if (now.isBefore(state.lockedUntil)) {
                    throw new BusinessException(429, LOCKED_MESSAGE);
                }
                attempts.remove(key, state);
                return;
            }
            if (state.windowStart != null && !now.isBefore(state.windowStart.plus(WINDOW))) {
                attempts.remove(key, state);
            }
        }
    }

    public void recordFailure(String scope, String username, String clientIp) {
        String key = key(scope, username, clientIp);
        Instant now = clock.instant();
        cleanupIfNeeded(now);
        attempts.compute(key, (k, current) -> {
            AttemptState state = current == null ? new AttemptState() : current;
            synchronized (state) {
                if (state.lockedUntil != null && !now.isBefore(state.lockedUntil)) {
                    state.reset();
                }
                if (state.windowStart == null || !now.isBefore(state.windowStart.plus(WINDOW))) {
                    state.reset();
                    state.windowStart = now;
                }
                if (state.lockedUntil != null) {
                    return state;
                }
                state.failures++;
                if (state.failures >= MAX_FAILURES) {
                    state.lockedUntil = now.plus(LOCK);
                }
                return state;
            }
        });
    }

    public void recordSuccess(String scope, String username, String clientIp) {
        attempts.remove(key(scope, username, clientIp));
    }

    public boolean isLocked(String scope, String username, String clientIp) {
        AttemptState state = attempts.get(key(scope, username, clientIp));
        if (state == null) {
            return false;
        }
        synchronized (state) {
            Instant now = clock.instant();
            if (state.lockedUntil == null) {
                return false;
            }
            if (now.isBefore(state.lockedUntil)) {
                return true;
            }
            attempts.remove(key(scope, username, clientIp), state);
            return false;
        }
    }

    private void cleanupIfNeeded(Instant now) {
        if (attempts.size() <= CLEANUP_THRESHOLD) {
            return;
        }
        attempts.entrySet().removeIf(entry -> {
            AttemptState state = entry.getValue();
            synchronized (state) {
                boolean expiredLock = state.lockedUntil != null && !now.isBefore(state.lockedUntil);
                boolean expiredWindow = state.windowStart != null && !now.isBefore(state.windowStart.plus(WINDOW));
                return expiredLock || expiredWindow;
            }
        });
    }

    private static String key(String scope, String username, String clientIp) {
        String user = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String ip = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        return (scope == null ? "" : scope) + "|" + user + "|" + ip;
    }

    private static final class AttemptState {
        private int failures;
        private Instant windowStart;
        private Instant lockedUntil;

        private void reset() {
            failures = 0;
            windowStart = null;
            lockedUntil = null;
        }
    }
}
