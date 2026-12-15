package com.buybeacon.backend.service;

import java.util.List;

public record CachedArea(boolean fresh, List<PhysicalStoreCandidate> stores) {
}
