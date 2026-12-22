package com.buybeacon.backend.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

@Component
public class CodeRequestLimiter {

    private static final Duration WINDOW = Duration.ofHours(1);
    private static final Duration MIN_EMAIL_INTERVAL = Duration.ofMinutes(1);
    private static final int MAX_PER_EMAIL = 5;
    private static final int MAX_PER_IP = 30;

    private final Clock clock;
    private final Map<String, Deque<Instant>> emails = new HashMap<>();
    private final Map<String, Deque<Instant>> ips = new HashMap<>();

    public CodeRequestLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean tryAcquire(String email, String ip) {
        Instant now = clock.instant();
        prune(emails, now);
        prune(ips, now);
        Deque<Instant> ipRequests = ips.computeIfAbsent(ip, key -> new ArrayDeque<>());
        if (ipRequests.size() >= MAX_PER_IP) {
            return false;
        }
        ipRequests.addLast(now);
        Deque<Instant> emailRequests = emails.computeIfAbsent(email, key -> new ArrayDeque<>());
        if (emailRequests.size() >= MAX_PER_EMAIL ||
                (!emailRequests.isEmpty() && now.isBefore(emailRequests.getLast().plus(MIN_EMAIL_INTERVAL)))) {
            return false;
        }
        emailRequests.addLast(now);
        return true;
    }

    private void prune(Map<String, Deque<Instant>> requests, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        requests.values().forEach(times -> {
            while (!times.isEmpty() && !times.getFirst().isAfter(cutoff)) {
                times.removeFirst();
            }
        });
        requests.values().removeIf(Deque::isEmpty);
    }
}
