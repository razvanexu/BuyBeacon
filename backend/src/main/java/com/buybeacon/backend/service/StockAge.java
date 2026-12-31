package com.buybeacon.backend.service;

import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.model.ProductAvailability;
import com.buybeacon.backend.model.StoreProduct;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

record StockAge(Instant now, Duration lowStockAge, Duration highStockAge) {

    static final int MAX_LOW_STOCK = 5;

    static StockAge now(Clock clock, AppSettingsService settings) {
        return new StockAge(clock.instant(),
                Duration.ofHours(settings.number(NumberSetting.LOW_STOCK_HOURS)),
                Duration.ofHours(settings.number(NumberSetting.HIGH_STOCK_HOURS)));
    }

    StockAge within(Integer companyDays) {
        return companyDays == null ? this : new StockAge(now, lowStockAge, Duration.ofDays(companyDays));
    }

    ProductAvailability availability(StoreProduct product) {
        if (product.stock() == null || product.stock() == 0) {
            return ProductAvailability.SOLD_HERE;
        }
        boolean isLow = product.stock() <= MAX_LOW_STOCK;
        if (product.updatedAt().plus(isLow ? lowStockAge : highStockAge).isAfter(now)) {
            return ProductAvailability.IN_STOCK;
        }
        return isLow ? ProductAvailability.SOLD_HERE : ProductAvailability.OLD_STOCK;
    }
}
