package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.repository.AppSettingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AppSettingsService {

    private static final Logger logger = LoggerFactory.getLogger(AppSettingsService.class);

    private final AppSettingRepository appSettingRepository;

    public AppSettingsService(AppSettingRepository appSettingRepository) {
        this.appSettingRepository = appSettingRepository;
    }

    public int positiveNumber(String key, int defaultValue) {
        try {
            int number = Integer.parseInt(read(key));
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException e) {
            logger.debug("Setting {} is not a number", key);
        }
        logger.warn("Setting {} is missing or invalid, using {}", key, defaultValue);
        return defaultValue;
    }

    public boolean isEnabled(String key) {
        return Boolean.parseBoolean(read(key));
    }

    private String read(String key) {
        return appSettingRepository.findById(key).map(AppSetting::getSettingValue).orElse("").trim();
    }
}
