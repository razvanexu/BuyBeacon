package com.buybeacon.backend.service;

import java.util.Map;

/**
 * A customer-facing physical store. Product relevance is inferred from its
 * category; this record does not claim that a branch has stock.
 */
public record PhysicalStoreCandidate(
        String sourceId,
        String name,
        double latitude,
        double longitude,
        String storeType,
        String source
) {

    PhysicalStoreCandidate atPlaceFrom(Map<String, DiscoveredShop> approvedPlaces) {
        DiscoveredShop place = approvedPlaces.get(sourceId);
        return place == null ? this : new PhysicalStoreCandidate(
                sourceId, name, place.latitude(), place.longitude(), storeType, source);
    }
}
