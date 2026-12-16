package com.buybeacon.backend.service;

import com.buybeacon.backend.model.ShopTypes;

import java.util.List;

public interface WebSearchService {

    List<DiscoveredShop> findShopLocations(ShopTypes shopTypes, Double latitude, Double longitude);
}
