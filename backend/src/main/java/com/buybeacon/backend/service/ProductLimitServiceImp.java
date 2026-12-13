package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.AppSettingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ProductLimitServiceImp implements ProductLimitService {

    static final String GUEST_KEY = "guest.max-products";
    static final String USER_KEY = "user.max-products";
    static final int DEFAULT_GUEST_LIMIT = 3;
    static final int DEFAULT_USER_LIMIT = 50;

    private static final Logger logger = LoggerFactory.getLogger(ProductLimitServiceImp.class);

    private final AppSettingRepository appSettingRepository;

    public ProductLimitServiceImp(AppSettingRepository appSettingRepository) {
        this.appSettingRepository = appSettingRepository;
    }

    @Override
    public int maxProducts(boolean loggedIn) {
        return loggedIn ? readLimit(USER_KEY, DEFAULT_USER_LIMIT) : readLimit(GUEST_KEY, DEFAULT_GUEST_LIMIT);
    }

    @Override
    public void checkLimit(int productCount, boolean loggedIn) {
        int maxProducts = maxProducts(loggedIn);
        if (productCount > maxProducts) {
            throw new ApiException(ErrorCode.PRODUCT_LIMIT_EXCEEDED,
                    "At most " + maxProducts + " products are allowed.");
        }
    }

    private int readLimit(String key, int defaultLimit) {
        String value = appSettingRepository.findById(key).map(AppSetting::getSettingValue).orElse("");
        try {
            int limit = Integer.parseInt(value.trim());
            if (limit > 0) {
                return limit;
            }
        } catch (NumberFormatException e) {
            logger.debug("Setting {} is not a number", key);
        }
        logger.warn("Setting {} is missing or invalid, using {}", key, defaultLimit);
        return defaultLimit;
    }
}
