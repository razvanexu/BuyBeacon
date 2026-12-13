package com.buybeacon.backend.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
public class LoginAttemptLimiter {

    static final int MAX_ATTEMPTS = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<Key, Attempts> attemptsByKey = new HashMap<>();
    private Instant lastCleanup;

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
        this.lastCleanup = clock.instant();
    }

    public synchronized boolean tryAcquire(String email, String clientIp) {
        Instant now = clock.instant();
        removeExpired(now);

        Key key = key(email, clientIp);
        Attempts attempts = attemptsByKey.get(key);
        if (attempts == null || attempts.isExpired(now)) {
            attemptsByKey.put(key, new Attempts(1, now));
            return true;
        }
        if (attempts.count() >= MAX_ATTEMPTS) {
            return false;
        }
        attemptsByKey.put(key, new Attempts(attempts.count() + 1, attempts.startedAt()));
        return true;
    }

    public synchronized void reset(String email, String clientIp) {
        attemptsByKey.remove(key(email, clientIp));
    }

    private void removeExpired(Instant now) {
        if (now.isBefore(lastCleanup.plus(CLEANUP_INTERVAL))) {
            return;
        }
        attemptsByKey.values().removeIf(attempts -> attempts.isExpired(now));
        lastCleanup = now;
    }

    private Key key(String email, String clientIp) {
        return new Key(email.trim().toLowerCase(Locale.ROOT), clientIp);
    }

    private record Key(String email, String clientIp) {
    }

    private record Attempts(int count, Instant startedAt) {

        boolean isExpired(Instant now) {
            return !now.isBefore(startedAt.plus(WINDOW));
        }
    }
}
