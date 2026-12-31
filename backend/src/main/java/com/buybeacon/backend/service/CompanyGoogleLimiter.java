package com.buybeacon.backend.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

@Component
public class CompanyGoogleLimiter {

    static final int MAX_PER_DAY = 3;
    private static final ZoneId ZONE = ZoneId.of("Europe/Bucharest");

    private final PlacesUsageService usage;
    private final Clock clock;
    private final Map<Long, Integer> searchesToday = new HashMap<>();
    private LocalDate today;

    public CompanyGoogleLimiter(PlacesUsageService usage, Clock clock) {
        this.usage = usage;
        this.clock = clock;
    }

    public synchronized boolean tryUse(long accountId) {
        LocalDate now = LocalDate.ofInstant(clock.instant(), ZONE);
        if (!now.equals(today)) {
            searchesToday.clear();
            today = now;
        }
        if (searchesToday.getOrDefault(accountId, 0) >= MAX_PER_DAY || !usage.tryUse()) {
            return false;
        }
        searchesToday.merge(accountId, 1, Integer::sum);
        return true;
    }
}
