package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.repository.AppSettingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class AppSettingsService {

    private static final String PLACES_ENABLED_KEY = "places.enabled";
    private static final String ACCOUNT_EMAILS_ENABLED_KEY = "account.emails-enabled";
    private static final Logger logger = LoggerFactory.getLogger(AppSettingsService.class);

    private final AppSettingRepository appSettingRepository;
    private final EmailSender emailSender;

    public AppSettingsService(AppSettingRepository appSettingRepository, EmailSender emailSender) {
        this.appSettingRepository = appSettingRepository;
        this.emailSender = emailSender;
    }

    public int number(NumberSetting setting) {
        try {
            int number = Integer.parseInt(read(setting.getKey()));
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException e) {
            logger.debug("Setting {} is not a number", setting.getKey());
        }
        logger.warn("Setting {} is missing or invalid, using {}", setting.getKey(), setting.getDefaultValue());
        return setting.getDefaultValue();
    }

    public boolean placesEnabled() {
        return Boolean.parseBoolean(read(PLACES_ENABLED_KEY));
    }

    public boolean accountEmailsEnabled() {
        return Boolean.parseBoolean(read(ACCOUNT_EMAILS_ENABLED_KEY));
    }

    public AppSettingsDto getSettings() {
        return new AppSettingsDto(
                number(NumberSetting.GUEST_MAX_PRODUCTS),
                number(NumberSetting.USER_MAX_PRODUCTS),
                number(NumberSetting.OSM_CACHE_DAYS),
                placesEnabled(),
                number(NumberSetting.PLACES_MIN_OSM_SHOPS),
                number(NumberSetting.PLACES_DAILY_CAP),
                accountEmailsEnabled(),
                number(NumberSetting.COMPANY_MAX_STORES),
                number(NumberSetting.LOW_STOCK_HOURS),
                number(NumberSetting.HIGH_STOCK_HOURS));
    }

    @Transactional
    public AppSettingsDto updateSettings(long adminId, AppSettingsDto changes) {
        List<AppSetting> changed = new ArrayList<>();
        addNumber(changed, NumberSetting.GUEST_MAX_PRODUCTS, changes.guestMaxProducts());
        addNumber(changed, NumberSetting.USER_MAX_PRODUCTS, changes.userMaxProducts());
        addNumber(changed, NumberSetting.OSM_CACHE_DAYS, changes.osmCacheDays());
        addNumber(changed, NumberSetting.PLACES_MIN_OSM_SHOPS, changes.placesMinOsmShops());
        addNumber(changed, NumberSetting.PLACES_DAILY_CAP, changes.placesDailyCap());
        addNumber(changed, NumberSetting.COMPANY_MAX_STORES, changes.companyMaxStores());
        addNumber(changed, NumberSetting.LOW_STOCK_HOURS, changes.lowStockHours());
        addNumber(changed, NumberSetting.HIGH_STOCK_HOURS, changes.highStockHours());
        if (changes.placesEnabled() != null) {
            changed.add(new AppSetting(PLACES_ENABLED_KEY, changes.placesEnabled().toString()));
        }
        if (changes.accountEmailsEnabled() != null) {
            if (changes.accountEmailsEnabled() && !emailSender.isConfigured()) {
                throw new ApiException(ErrorCode.INVALID_SETTING, "SMTP must be configured before enabling account emails.");
            }
            changed.add(new AppSetting(ACCOUNT_EMAILS_ENABLED_KEY, changes.accountEmailsEnabled().toString()));
        }
        if (changed.isEmpty()) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        appSettingRepository.saveAll(changed);
        changed.forEach(setting -> logger.info("Admin {} set {} to {}",
                adminId, setting.getSettingKey(), setting.getSettingValue()));
        return getSettings();
    }

    private void addNumber(List<AppSetting> changed, NumberSetting setting, Integer value) {
        if (value == null) {
            return;
        }
        if (!setting.allows(value)) {
            throw new ApiException(ErrorCode.INVALID_SETTING, setting.getKey() + " must be between "
                    + setting.getMin() + " and " + setting.getMax() + ".");
        }
        changed.add(new AppSetting(setting.getKey(), value.toString()));
    }

    private String read(String key) {
        return appSettingRepository.findById(key).map(AppSetting::getSettingValue).orElse("").trim();
    }
}
