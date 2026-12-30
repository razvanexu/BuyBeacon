package com.buybeacon.backend.service;

import com.buybeacon.backend.model.ProductAvailability;

import java.util.Map;

public record CompanyShop(DiscoveredShop shop, Map<String, ProductAvailability> products) {
}
