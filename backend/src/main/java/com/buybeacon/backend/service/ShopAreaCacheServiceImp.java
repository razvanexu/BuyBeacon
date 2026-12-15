package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.entity.CachedShop;
import com.buybeacon.backend.entity.ShopArea;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.repository.AppSettingRepository;
import com.buybeacon.backend.repository.ShopAreaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class ShopAreaCacheServiceImp implements ShopAreaCacheService {

    static final String CACHE_DAYS_KEY = "osm.cache-days";
    static final int DEFAULT_CACHE_DAYS = 7;
    static final int RETENTION_DAYS = 30;

    private static final String SOURCE = "openstreetmap";
    private static final Logger logger = LoggerFactory.getLogger(ShopAreaCacheServiceImp.class);

    private final ShopAreaRepository shopAreaRepository;
    private final AppSettingRepository appSettingRepository;

    public ShopAreaCacheServiceImp(ShopAreaRepository shopAreaRepository, AppSettingRepository appSettingRepository) {
        this.shopAreaRepository = shopAreaRepository;
        this.appSettingRepository = appSettingRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CachedArea> find(MapCell cell, String osmTags, int radiusMeters) {
        return shopAreaRepository.findByCellXAndCellYAndOsmTags(cell.x(), cell.y(), osmTags)
                .map(area -> new CachedArea(isFresh(area, radiusMeters), toStores(area)));
    }

    @Override
    @Transactional
    public void save(MapCell cell, String osmTags, int radiusMeters, List<PhysicalStoreCandidate> stores) {
        Instant now = Instant.now();
        int retentionDays = Math.max(RETENTION_DAYS, cacheDays());
        shopAreaRepository.deleteByFetchedAtBefore(now.minus(Duration.ofDays(retentionDays)));
        shopAreaRepository.flush();

        ShopArea area = shopAreaRepository.findByCellXAndCellYAndOsmTags(cell.x(), cell.y(), osmTags)
                .orElseGet(() -> new ShopArea(cell.x(), cell.y(), osmTags));
        area.refresh(radiusMeters, now, stores.stream().map(this::toCachedShop).toList());
        shopAreaRepository.save(area);
    }

    private boolean isFresh(ShopArea area, int radiusMeters) {
        return area.getRadiusMeters() == radiusMeters
                && area.getFetchedAt().plus(Duration.ofDays(cacheDays())).isAfter(Instant.now());
    }

    private List<PhysicalStoreCandidate> toStores(ShopArea area) {
        return area.getShops().stream()
                .map(shop -> new PhysicalStoreCandidate(shop.getSourceId(), shop.getName(),
                        shop.getLatitude(), shop.getLongitude(), shop.getStoreType(), SOURCE))
                .toList();
    }

    private CachedShop toCachedShop(PhysicalStoreCandidate store) {
        return new CachedShop(
                store.sourceId(), store.name(), store.latitude(), store.longitude(), store.storeType());
    }

    private int cacheDays() {
        String value = appSettingRepository.findById(CACHE_DAYS_KEY).map(AppSetting::getSettingValue).orElse("");
        try {
            int days = Integer.parseInt(value.trim());
            if (days > 0) {
                return days;
            }
        } catch (NumberFormatException e) {
            logger.debug("Setting {} is not a number", CACHE_DAYS_KEY);
        }
        logger.warn("Setting {} is missing or invalid, using {}", CACHE_DAYS_KEY, DEFAULT_CACHE_DAYS);
        return DEFAULT_CACHE_DAYS;
    }
}
