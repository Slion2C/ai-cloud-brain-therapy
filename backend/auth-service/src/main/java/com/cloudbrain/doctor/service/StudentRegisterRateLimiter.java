package com.cloudbrain.doctor.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory sliding window per client IP. One auth instance runs in the pilot, so no shared store is needed. */
@Component
public class StudentRegisterRateLimiter {

    static final int LIMIT = 5;
    static final long WINDOW_MILLIS = 60_000L;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public boolean tryAcquire(String ip) {
        return tryAcquire(ip, System.currentTimeMillis());
    }

    boolean tryAcquire(String ip, long now) {
        if (hits.size() > 10_000) {
            hits.entrySet().removeIf(e -> e.getValue().isEmpty() || now - e.getValue().peekLast() > WINDOW_MILLIS);
        }
        Deque<Long> window = hits.computeIfAbsent(ip == null ? "unknown" : ip, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_MILLIS) {
                window.pollFirst();
            }
            if (window.size() >= LIMIT) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
