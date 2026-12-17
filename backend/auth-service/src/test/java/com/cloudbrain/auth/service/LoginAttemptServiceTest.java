package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptServiceTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-17T00:00:00Z"));
    private final LoginAttemptService service = new LoginAttemptService(clock);

    @Test
    void locksAfterFiveFailuresAndUnlocksAfterLockPeriod() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES; i++) {
            service.recordFailure("patient", "patient001", "10.0.0.1");
        }
        assertThat(service.isLocked("patient", "patient001", "10.0.0.1")).isTrue();
        assertThatThrownBy(() -> service.checkAllowed("patient", "patient001", "10.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(429))
                .hasMessage(LoginAttemptService.LOCKED_MESSAGE);

        clock.advance(LoginAttemptService.LOCK.plusSeconds(1));
        assertThat(service.isLocked("patient", "patient001", "10.0.0.1")).isFalse();
        service.checkAllowed("patient", "patient001", "10.0.0.1");
    }

    @Test
    void successClearsFailureCounter() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("doctor", "doctor001", "10.0.0.2");
        }
        service.recordSuccess("doctor", "doctor001", "10.0.0.2");
        for (int i = 0; i < 4; i++) {
            service.recordFailure("doctor", "doctor001", "10.0.0.2");
        }
        assertThat(service.isLocked("doctor", "doctor001", "10.0.0.2")).isFalse();
    }

    @Test
    void failuresAreIsolatedByScopeUserAndClientIp() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES; i++) {
            service.recordFailure("patient", "patient001", "10.0.0.1");
        }
        assertThat(service.isLocked("patient", "patient001", "10.0.0.1")).isTrue();
        assertThat(service.isLocked("patient", "patient001", "10.0.0.2")).isFalse();
        assertThat(service.isLocked("patient", "PATIENT001", " 10.0.0.1 ")).isTrue();
        assertThat(service.isLocked("doctor", "patient001", "10.0.0.1")).isFalse();
    }

    @Test
    void oldFailuresOutsideWindowDoNotCount() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("admin", "admin", "10.0.0.3");
        }
        clock.advance(LoginAttemptService.WINDOW.plusSeconds(1));
        service.recordFailure("admin", "admin", "10.0.0.3");
        assertThat(service.isLocked("admin", "admin", "10.0.0.3")).isFalse();
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
