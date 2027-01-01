package com.buybeacon.backend.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
public class LoginAttemptLimiter {

    static final int MAX_ATTEMPTS = 10;
    static final int MAX_ATTEMPTS_PER_ACCOUNT = 50;
    static final int MAX_ATTEMPTS_PER_CLIENT = 100;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<Key, Attempts> attemptsByKey = new HashMap<>();
    private Instant lastCleanup;

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
        this.lastCleanup = clock.instant();
    }

    public synchronized boolean tryAcquire(PasswordCheck check, String email, String clientIp) {
        Instant now = clock.instant();
        removeExpired(now);

        Map<Key, Integer> limits = Map.of(
                Key.accountAndClient(check, email, clientIp), MAX_ATTEMPTS,
                Key.account(check, email), MAX_ATTEMPTS_PER_ACCOUNT,
                Key.client(check, clientIp), MAX_ATTEMPTS_PER_CLIENT);
        if (limits.entrySet().stream().anyMatch(limit -> count(limit.getKey(), now) >= limit.getValue())) {
            return false;
        }
        limits.keySet().forEach(key -> add(key, now));
        return true;
    }

    public synchronized boolean isBlocked(PasswordCheck check, String clientIp) {
        return count(Key.client(check, clientIp), clock.instant()) >= MAX_ATTEMPTS_PER_CLIENT;
    }

    public synchronized void addFailure(PasswordCheck check, String clientIp) {
        Instant now = clock.instant();
        removeExpired(now);
        add(Key.client(check, clientIp), now);
    }

    public synchronized void reset(PasswordCheck check, String email, String clientIp) {
        attemptsByKey.remove(Key.accountAndClient(check, email, clientIp));
        attemptsByKey.remove(Key.account(check, email));
    }

    public synchronized void clearAccount(String email, PasswordCheck... checks) {
        for (PasswordCheck check : checks) {
            String account = Key.account(check, email).email();
            attemptsByKey.keySet().removeIf(key -> key.check() == check && account.equals(key.email()));
        }
    }

    public void clearAccountAfterCommit(String email, PasswordCheck... checks) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            clearAccount(email, checks);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                clearAccount(email, checks);
            }
        });
    }

    private void add(Key key, Instant now) {
        attemptsByKey.merge(key, new Attempts(1, now),
                (saved, first) -> saved.isExpired(now) ? first : saved.next());
    }

    private int count(Key key, Instant now) {
        Attempts attempts = attemptsByKey.get(key);
        return attempts == null || attempts.isExpired(now) ? 0 : attempts.count();
    }

    private void removeExpired(Instant now) {
        if (now.isBefore(lastCleanup.plus(CLEANUP_INTERVAL))) {
            return;
        }
        attemptsByKey.values().removeIf(attempts -> attempts.isExpired(now));
        lastCleanup = now;
    }

    private record Key(PasswordCheck check, String email, String clientIp) {

        static Key accountAndClient(PasswordCheck check, String email, String clientIp) {
            return new Key(check, normalize(email), clientIp);
        }

        static Key account(PasswordCheck check, String email) {
            return new Key(check, normalize(email), null);
        }

        static Key client(PasswordCheck check, String clientIp) {
            return new Key(check, null, clientIp);
        }

        private static String normalize(String email) {
            return email.trim().toLowerCase(Locale.ROOT);
        }
    }

    private record Attempts(int count, Instant startedAt) {

        Attempts next() {
            return new Attempts(count + 1, startedAt);
        }

        boolean isExpired(Instant now) {
            return !now.isBefore(startedAt.plus(WINDOW));
        }
    }
}
