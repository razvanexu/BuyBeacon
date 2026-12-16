package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.CachedShop;
import com.buybeacon.backend.entity.ShopArea;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.repository.ShopAreaRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class ShopAreaCacheServiceImp implements ShopAreaCacheService {

    static final int RETENTION_DAYS = 30;

    private static final String SOURCE = "openstreetmap";

    private final ShopAreaRepository shopAreaRepository;
    private final AppSettingsService appSettingsService;

    public ShopAreaCacheServiceImp(ShopAreaRepository shopAreaRepository, AppSettingsService appSettingsService) {
        this.shopAreaRepository = shopAreaRepository;
        this.appSettingsService = appSettingsService;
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

    @Override
    @Transactional(readOnly = true)
    public Optional<PhysicalStoreCandidate> findShop(String sourceId) {
        return shopAreaRepository.findShops(sourceId, Limit.of(1)).stream().map(this::toStore).findFirst();
    }

    private boolean isFresh(ShopArea area, int radiusMeters) {
        return area.getRadiusMeters() == radiusMeters
                && area.getFetchedAt().plus(Duration.ofDays(cacheDays())).isAfter(Instant.now());
    }

    private List<PhysicalStoreCandidate> toStores(ShopArea area) {
        return area.getShops().stream().map(this::toStore).toList();
    }

    private PhysicalStoreCandidate toStore(CachedShop shop) {
        return new PhysicalStoreCandidate(shop.getSourceId(), shop.getName(),
                shop.getLatitude(), shop.getLongitude(), shop.getStoreType(), SOURCE);
    }

    private CachedShop toCachedShop(PhysicalStoreCandidate store) {
        return new CachedShop(
                store.sourceId(), store.name(), store.latitude(), store.longitude(), store.storeType());
    }

    private int cacheDays() {
        return appSettingsService.number(NumberSetting.OSM_CACHE_DAYS);
    }
}
