package com.buybeacon.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static com.buybeacon.backend.service.PasswordCheck.COMPANY_LOGIN;
import static com.buybeacon.backend.service.PasswordCheck.LOGIN;
import static com.buybeacon.backend.service.PasswordCheck.PASSWORD_CHANGE;
import static com.buybeacon.backend.service.PasswordCheck.STORE_API_KEY;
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

        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
        assertThat(limiter.tryAcquire(LOGIN, " ANA@example.com ", IP)).isFalse();
    }

    @Test
    void allowsAgainWhenTheWindowEnds() {
        useAllAttempts();

        now = now.plus(LoginAttemptLimiter.WINDOW).minusSeconds(1);
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();

        now = now.plusSeconds(1);
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isTrue();
    }

    @Test
    void otherEmailsAndAddressesAreNotBlocked() {
        useAllAttempts();

        assertThat(limiter.tryAcquire(LOGIN, "dan@example.com", IP)).isTrue();
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
    }

    @Test
    void resetClearsTheAttempts() {
        useAllAttempts();
        limiter.reset(LOGIN, EMAIL, IP);

        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isTrue();
    }

    @Test
    void oneClientCannotTryManyAccounts() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_CLIENT; i++) {
            assertThat(limiter.tryAcquire(LOGIN, "user" + i + "@example.com", IP)).isTrue();
            limiter.reset(LOGIN, "user" + i + "@example.com", IP);
        }

        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
        now = now.plus(LoginAttemptLimiter.WINDOW);
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isTrue();
    }

    @Test
    void oneAccountCannotBeTriedFromManyClients() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_ACCOUNT; i++) {
            assertThat(limiter.tryAcquire(LOGIN, EMAIL, "198.51.100." + i)).isTrue();
        }

        assertThat(limiter.tryAcquire(LOGIN, " ANA@example.com ", "203.0.113.2")).isFalse();
        assertThat(limiter.tryAcquire(LOGIN, "dan@example.com", "203.0.113.2")).isTrue();
        now = now.plus(LoginAttemptLimiter.WINDOW);
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
    }

    @Test
    void successClearsTheAttemptsOnTheAccount() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_ACCOUNT; i++) {
            limiter.tryAcquire(LOGIN, EMAIL, "198.51.100." + i);
        }
        limiter.reset(LOGIN, EMAIL, "198.51.100.1");

        assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
    }

    @Test
    void oneBlockedClientCannotLockTheAccountForOthers() {
        useAllAttempts();
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_CLIENT; i++) {
            assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
        }

        assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
        assertThat(limiter.tryAcquire(LOGIN, "dan@example.com", IP)).isTrue();
    }

    @Test
    void eachPasswordCheckHasItsOwnLimits() {
        useAllAttempts();

        assertThat(limiter.tryAcquire(PASSWORD_CHANGE, EMAIL, IP)).isTrue();
        assertThat(limiter.tryAcquire(COMPANY_LOGIN, EMAIL, IP)).isTrue();
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
    }

    @Test
    void clearingAnAccountFreesItForEveryClientButKeepsTheOtherLimits() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_CLIENT / LoginAttemptLimiter.MAX_ATTEMPTS; i++) {
            for (int j = 0; j < LoginAttemptLimiter.MAX_ATTEMPTS; j++) {
                limiter.tryAcquire(LOGIN, i == 0 ? EMAIL : "user" + i + "@example.com", IP);
            }
        }
        while (limiter.tryAcquire(COMPANY_LOGIN, EMAIL, IP)) {
            assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
        }
        limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2");
        limiter.clearAccount(" ANA@example.com ", LOGIN);

        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS; i++) {
            assertThat(limiter.tryAcquire(LOGIN, EMAIL, "203.0.113.2")).isTrue();
        }
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
        assertThat(limiter.tryAcquire(COMPANY_LOGIN, EMAIL, IP)).isFalse();
    }

    @Test
    void cleanupKeepsActiveAttempts() {
        useAllAttempts();
        now = now.plus(Duration.ofMinutes(2));

        assertThat(limiter.tryAcquire(LOGIN, "dan@example.com", IP)).isTrue();
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isFalse();
    }

    @Test
    void onlyReportedFailuresBlockAClient() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS_PER_CLIENT; i++) {
            assertThat(limiter.isBlocked(STORE_API_KEY, IP)).isFalse();
            limiter.addFailure(STORE_API_KEY, IP);
        }

        assertThat(limiter.isBlocked(STORE_API_KEY, IP)).isTrue();
        assertThat(limiter.isBlocked(STORE_API_KEY, "203.0.113.2")).isFalse();
        assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isTrue();
        now = now.plus(LoginAttemptLimiter.WINDOW);
        assertThat(limiter.isBlocked(STORE_API_KEY, IP)).isFalse();
    }

    private void useAllAttempts() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_ATTEMPTS; i++) {
            assertThat(limiter.tryAcquire(LOGIN, EMAIL, IP)).isTrue();
        }
    }
}
