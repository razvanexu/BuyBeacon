package com.buybeacon.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CodeRequestLimiterTest {

    private static final String EMAIL = "ana@example.com";
    private static final String IP = "203.0.113.1";
    private final Clock clock = mock(Clock.class);
    private Instant now = Instant.parse("2026-12-22T09:00:00Z");
    private CodeRequestLimiter limiter;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenAnswer(invocation -> now);
        limiter = new CodeRequestLimiter(clock);
    }

    @Test
    void enforcesMinuteBetweenRequestsEvenFromDifferentAddresses() {
        assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
        now = now.plusSeconds(59);
        assertThat(limiter.tryAcquire(EMAIL, "203.0.113.2")).isFalse();
        now = now.plusSeconds(1);
        assertThat(limiter.tryAcquire(EMAIL, "203.0.113.2")).isTrue();
    }

    @Test
    void enforcesFiveRequestsInRollingHour() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
            now = now.plus(Duration.ofMinutes(1));
        }
        assertThat(limiter.tryAcquire(EMAIL, "203.0.113.2")).isFalse();
        now = now.plus(Duration.ofMinutes(55));
        assertThat(limiter.tryAcquire(EMAIL, IP)).isTrue();
    }

    @Test
    void limitsRequestsAcrossDifferentEmailAddressesFromSameIp() {
        for (int i = 0; i < 30; i++) {
            assertThat(limiter.tryAcquire(i + "@example.com", IP)).isTrue();
        }
        assertThat(limiter.tryAcquire(EMAIL, IP)).isFalse();
        assertThat(limiter.tryAcquire(EMAIL, "203.0.113.2")).isTrue();
    }
}
