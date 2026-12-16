package com.buybeacon.backend.service;

import com.buybeacon.backend.model.MapCell;

import java.util.List;
import java.util.Optional;

public interface ShopAreaCacheService {

    Optional<CachedArea> find(MapCell cell, String osmTags, int radiusMeters);

    void save(MapCell cell, String osmTags, int radiusMeters, List<PhysicalStoreCandidate> stores);

    Optional<PhysicalStoreCandidate> findShop(String sourceId);
}
