package com.buybeacon.backend.model;

public enum NumberSetting {
    GUEST_MAX_PRODUCTS("guest.max-products", 3, 1, 50),
    USER_MAX_PRODUCTS("user.max-products", 50, 1, 200),
    OSM_CACHE_DAYS("osm.cache-days", 7, 1, 30),
    PLACES_MIN_OSM_SHOPS("places.min-osm-shops", 5, 1, 40),
    PLACES_DAILY_CAP("places.daily-cap", 150, 1, 1000),
    COMPANY_MAX_STORES("company.max-stores", 10, 1, 100),
    LOW_STOCK_HOURS("stock.low-hours", 24, 1, 168),
    HIGH_STOCK_HOURS("stock.high-hours", 168, 1, 720);

    private final String key;
    private final int defaultValue;
    private final int min;
    private final int max;

    NumberSetting(String key, int defaultValue, int min, int max) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
    }

    public String getKey() {
        return key;
    }

    public int getDefaultValue() {
        return defaultValue;
    }

    public int getMin() {
        return min;
    }

    public int getMax() {
        return max;
    }

    public boolean allows(int value) {
        return value >= min && value <= max;
    }
}
