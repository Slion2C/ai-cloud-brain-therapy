package com.cloudbrain.registration.service;

import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Redis read model for {@code GET /api/registration/schedules}.
 *
 * <p>The cached payload still includes slots that have already ended. Callers apply the
 * clinic-clock filter on every read, so a short TTL does not freeze "this slot is over".
 * Quota and schedule edits evict the key after the writing transaction commits.
 * Redis errors are logged and ignored so a cache outage falls back to MySQL.</p>
 */
@Component
public class ScheduleAvailabilityCache {

    public static final Duration TTL = Duration.ofMinutes(3);
    public static final String KEY_PREFIX = "cloudbrain:registration:available-schedules:v1:";

    private static final Logger log = LoggerFactory.getLogger(ScheduleAvailabilityCache.class);
    private static final TypeReference<List<AvailableScheduleResponse>> LIST_TYPE = new TypeReference<>() {
    };

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    @Autowired
    public ScheduleAvailabilityCache(StringRedisTemplate redis) {
        this(redis, new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
    }

    ScheduleAvailabilityCache(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public Optional<List<AvailableScheduleResponse>> get(Long departmentId, LocalDate visitDate) {
        if (departmentId == null || visitDate == null) {
            return Optional.empty();
        }
        String key = key(departmentId, visitDate);
        try {
            String json = redis.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            List<AvailableScheduleResponse> value = objectMapper.readValue(json, LIST_TYPE);
            return Optional.of(value == null ? List.of() : List.copyOf(value));
        } catch (Exception ex) {
            log.warn("schedule cache read failed key={} cause={}", key, ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    public void put(Long departmentId, LocalDate visitDate, List<AvailableScheduleResponse> schedules) {
        if (departmentId == null || visitDate == null || schedules == null) {
            return;
        }
        String key = key(departmentId, visitDate);
        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(schedules), TTL);
        } catch (Exception ex) {
            log.warn("schedule cache write failed key={} cause={}", key, ex.getClass().getSimpleName());
        }
    }

    public void evict(Long departmentId, LocalDate visitDate) {
        if (departmentId == null || visitDate == null) {
            return;
        }
        String key = key(departmentId, visitDate);
        try {
            redis.delete(key);
        } catch (Exception ex) {
            log.warn("schedule cache evict failed key={} cause={}", key, ex.getClass().getSimpleName());
        }
    }

    /**
     * Drops the key after the surrounding transaction commits. Outside a transaction the key is
     * dropped immediately. A Redis failure does not roll back the business write.
     */
    public void evictAfterCommit(Long departmentId, LocalDate visitDate) {
        if (departmentId == null || visitDate == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(departmentId, visitDate);
                }
            });
            return;
        }
        evict(departmentId, visitDate);
    }

    public static String key(Long departmentId, LocalDate visitDate) {
        return KEY_PREFIX + departmentId + ":" + visitDate;
    }
}
