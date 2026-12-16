package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.NumberSetting;
import org.springframework.stereotype.Service;

@Service
public class ProductLimitServiceImp implements ProductLimitService {

    private final AppSettingsService appSettingsService;

    public ProductLimitServiceImp(AppSettingsService appSettingsService) {
        this.appSettingsService = appSettingsService;
    }

    @Override
    public int maxProducts(boolean loggedIn) {
        return appSettingsService.number(
                loggedIn ? NumberSetting.USER_MAX_PRODUCTS : NumberSetting.GUEST_MAX_PRODUCTS);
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
