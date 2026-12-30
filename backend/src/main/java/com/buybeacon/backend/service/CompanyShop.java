package com.buybeacon.backend.service;

import com.buybeacon.backend.model.ProductAvailability;

import java.util.Map;

public record CompanyShop(String storeId, DiscoveredShop shop, Map<String, ProductAvailability> products) {
}
