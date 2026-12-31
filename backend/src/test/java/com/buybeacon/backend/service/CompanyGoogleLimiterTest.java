package com.buybeacon.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyGoogleLimiterTest {

    private final PlacesUsageService usage = mock();
    private final Clock clock = mock();
    private final CompanyGoogleLimiter limiter = new CompanyGoogleLimiter(usage, clock);

    @BeforeEach
    void allowGoogle() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-31T21:59:00Z"));
        when(usage.tryUse()).thenReturn(true);
    }

    @Test
    void eachCompanyHasThreeSearchesUntilMidnightInRomania() {
        assertThat(limiter.tryUse(1)).isTrue();
        assertThat(limiter.tryUse(1)).isTrue();
        assertThat(limiter.tryUse(1)).isTrue();

        assertThat(limiter.tryUse(1)).isFalse();
        verify(usage, times(3)).tryUse();
        assertThat(limiter.tryUse(2)).isTrue();

        when(clock.instant()).thenReturn(Instant.parse("2026-12-31T22:00:00Z"));
        assertThat(limiter.tryUse(1)).isTrue();
    }

    @Test
    void theGeneralLimitStillCountsAndDoesNotUseUpTheOwnSearches() {
        when(usage.tryUse()).thenReturn(false);
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryUse(1)).isFalse();
        }

        when(usage.tryUse()).thenReturn(true);
        assertThat(limiter.tryUse(1)).isTrue();
    }
}
