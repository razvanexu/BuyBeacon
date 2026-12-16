package com.buybeacon.backend.service;

import java.util.List;

public interface PhysicalStoreDiscoveryService {
    List<PhysicalStoreCandidate> findNearby(List<String> osmTags, double latitude, double longitude);

    List<PhysicalStoreCandidate> findAllNearby(List<String> osmTags, double latitude, double longitude);
}
