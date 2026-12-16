package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.springframework.stereotype.Service;

@Service
public class ProductLimitServiceImp implements ProductLimitService {

    static final String GUEST_KEY = "guest.max-products";
    static final String USER_KEY = "user.max-products";
    static final int DEFAULT_GUEST_LIMIT = 3;
    static final int DEFAULT_USER_LIMIT = 50;

    private final AppSettingsService appSettingsService;

    public ProductLimitServiceImp(AppSettingsService appSettingsService) {
        this.appSettingsService = appSettingsService;
    }

    @Override
    public int maxProducts(boolean loggedIn) {
        return loggedIn
                ? appSettingsService.positiveNumber(USER_KEY, DEFAULT_USER_LIMIT)
                : appSettingsService.positiveNumber(GUEST_KEY, DEFAULT_GUEST_LIMIT);
    }

    @Override
    public void checkLimit(int productCount, boolean loggedIn) {
        int maxProducts = maxProducts(loggedIn);
        if (productCount > maxProducts) {
            throw new ApiException(ErrorCode.PRODUCT_LIMIT_EXCEEDED,
                    "At most " + maxProducts + " products are allowed.");
        }
    }
}
