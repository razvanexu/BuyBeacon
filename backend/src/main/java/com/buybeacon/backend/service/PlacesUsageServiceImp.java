package com.buybeacon.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class PlacesUsageServiceImp implements PlacesUsageService {

    static final String ENABLED_KEY = "places.enabled";
    static final String DAILY_CAP_KEY = "places.daily-cap";
    static final int DEFAULT_DAILY_CAP = 150;

    private static final String API = "places";
    private static final ZoneId ZONE = ZoneId.of("Europe/Bucharest");
    private static final Logger logger = LoggerFactory.getLogger(PlacesUsageServiceImp.class);

    private final JdbcTemplate jdbcTemplate;
    private final AppSettingsService appSettingsService;

    public PlacesUsageServiceImp(JdbcTemplate jdbcTemplate, AppSettingsService appSettingsService) {
        this.jdbcTemplate = jdbcTemplate;
        this.appSettingsService = appSettingsService;
    }

    @Override
    public boolean tryUse() {
        if (!appSettingsService.isEnabled(ENABLED_KEY)) {
            return false;
        }
        LocalDate today = LocalDate.now(ZONE);
        int dailyCap = appSettingsService.positiveNumber(DAILY_CAP_KEY, DEFAULT_DAILY_CAP);
        boolean allowed = countCall(today, dailyCap) || startDay(today) || countCall(today, dailyCap);
        if (!allowed) {
            logger.warn("The daily cap of {} Places calls is reached", dailyCap);
        }
        return allowed;
    }

    private boolean countCall(LocalDate day, int dailyCap) {
        return jdbcTemplate.update(
                "UPDATE external_api_usage SET calls = calls + 1 WHERE api = ? AND usage_date = ? AND calls < ?",
                API, day, dailyCap) == 1;
    }

    private boolean startDay(LocalDate day) {
        Integer days = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM external_api_usage WHERE api = ? AND usage_date = ?", Integer.class, API, day);
        if (days != null && days > 0) {
            return false;
        }
        try {
            return jdbcTemplate.update(
                    "INSERT INTO external_api_usage (api, usage_date, calls) VALUES (?, ?, 1)", API, day) == 1;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}
