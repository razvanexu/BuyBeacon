package com.buybeacon.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginAttemptLimiterTest {

    private static final String EMAIL = "ana@example.com";
    private static final String IP = "203.0.113.1";

    private final Clock clock = mock(Clock.class);
    private Instant now = Instant.parse("2026-12-13T10:00:00Z");
    private LoginAttemptLimiter limiter;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenAnswer(invocation -> now);
        limiter = new LoginAttemptLimiter(clock);
    }

    @Test
    void blocksAfterTheMaximumNumberOfAttempts() {
        useAllAttempts();

        assertThat(limiter.tryAcquire(EMAIL, IP)).isFalse();
        assertThat(limiter.tryAcquire(" ANA@example.com ", IP)).isFalse();
    }

    @Test
    void allowsAgainWhenTheWindowEnds() {
        useAllAttempts();

        now = now.plus(LoginAttemptLimiter.WINDOW).minusSeconds(1);
        assertThat(limiter.tryAcquire(EMAIL, IP)).isFalse();

        now = now.plusSeconds(1);
        assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
    }

    @Test
    void otherEmailsAndAddressesAreNotBlocked() {
        useAllAttempts();

        assertThat(limiter.tryAcquire("dan@example.com", IP)).isTrue();
        assertThat(limiter.tryAcquire(EMAIL, "203.0.113.2")).isTrue();
    }

    @Test
    void resetClearsTheAttempts() {
        useAllAttempts();
        limiter.reset(EMAIL, IP);

        assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
    }

    @Test
    void cleanupKeepsActiveAttempts() {
        useAllAttempts();
        now = now.plus(Duration.ofMinutes(2));

        assertThat(limiter.tryAcquire("dan@example.com", IP)).isTrue();
        assertThat(limiter.tryAcquire(EMAIL, IP)).isFalse();
    }

    private void useAllAttempts() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS; i++) {
            assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
        }
    }
}
