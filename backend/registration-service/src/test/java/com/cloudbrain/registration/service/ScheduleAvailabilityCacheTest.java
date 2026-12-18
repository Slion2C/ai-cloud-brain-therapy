package com.cloudbrain.registration.service;

import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScheduleAvailabilityCacheTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final ScheduleAvailabilityCache cache = new ScheduleAvailabilityCache(redis, objectMapper);
    private final LocalDate date = LocalDate.of(2026, 12, 20);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void roundTripKeepsSlotsAndUsesThreeMinuteTtl() throws Exception {
        AvailableScheduleResponse schedule = sample();
        when(values.get(ScheduleAvailabilityCache.key(2L, date))).thenReturn(null);

        assertThat(cache.get(2L, date)).isEmpty();
        cache.put(2L, date, List.of(schedule));

        verify(values).set(eq(ScheduleAvailabilityCache.key(2L, date)), anyString(), eq(Duration.ofMinutes(3)));
        String json = objectMapper.writeValueAsString(List.of(schedule));
        when(values.get(ScheduleAvailabilityCache.key(2L, date))).thenReturn(json);

        assertThat(cache.get(2L, date)).contains(List.of(schedule));
        assertThat(ScheduleAvailabilityCache.TTL).isEqualTo(Duration.ofMinutes(3));
    }

    @Test
    void redisErrorsDoNotPropagate() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("down"));
        doThrow(new IllegalStateException("down")).when(values)
                .set(anyString(), anyString(), any(Duration.class));
        doThrow(new IllegalStateException("down")).when(redis).delete(anyString());

        assertThat(cache.get(2L, date)).isEmpty();
        cache.put(2L, date, List.of(sample()));
        cache.evict(2L, date);
    }

    @Test
    void evictWaitsForCommitWhenATransactionIsOpen() {
        TransactionSynchronizationManager.initSynchronization();
        cache.evictAfterCommit(2L, date);

        verify(redis, never()).delete(anyString());
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
        verify(redis).delete(ScheduleAvailabilityCache.key(2L, date));
    }

    @Test
    void evictIsImmediateOutsideATransaction() {
        cache.evictAfterCommit(2L, date);
        verify(redis).delete(ScheduleAvailabilityCache.key(2L, date));
    }

    @Test
    void productionMapperPayloadRoundTrips() {
        ScheduleAvailabilityCache production = new ScheduleAvailabilityCache(redis);
        AvailableScheduleResponse schedule = sample();
        production.put(2L, date, List.of(schedule));

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq(ScheduleAvailabilityCache.key(2L, date)), json.capture(), eq(Duration.ofMinutes(3)));
        when(values.get(ScheduleAvailabilityCache.key(2L, date))).thenReturn(json.getValue());

        assertThat(production.get(2L, date)).contains(List.of(schedule));
    }

    @Test
    void corruptJsonIsAMissAndEmptyArrayIsAHit() {
        when(values.get(ScheduleAvailabilityCache.key(2L, date))).thenReturn("{not-json");
        assertThat(cache.get(2L, date)).isEmpty();

        when(values.get(ScheduleAvailabilityCache.key(2L, date))).thenReturn("[]");
        assertThat(cache.get(2L, date)).contains(List.of());
    }

    @Test
    void rollbackDoesNotEvict() {
        TransactionSynchronizationManager.initSynchronization();
        cache.evictAfterCommit(2L, date);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(redis, never()).delete(anyString());
    }

    private static AvailableScheduleResponse sample() {
        return new AvailableScheduleResponse(
                10L, 3L, "演练医生", 2L, "性能演练神经内科", "主治医师", "性能演练",
                LocalDate.of(2026, 12, 20), "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0), 8, 4, 8, 4, "OPEN",
                List.of(new AvailableScheduleResponse.ScheduleSlotResponse(
                        101L, "10:00-10:30", LocalTime.of(10, 0), LocalTime.of(10, 30), 2, 1, true)));
    }
}
