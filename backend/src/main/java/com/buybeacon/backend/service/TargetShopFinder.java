package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.TargetShop;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class TargetShopFinder {

    private static final Logger logger = LoggerFactory.getLogger(TargetShopFinder.class);
    private static final Pattern PLACE_ID = Pattern.compile("[A-Za-z0-9_-]{1,94}");

    private final ShopAreaCacheService shopAreaCacheService;
    private final GooglePlacesClient googlePlacesClient;
    private final PlacesUsageService placesUsageService;

    public TargetShopFinder(ShopAreaCacheService shopAreaCacheService,
                            GooglePlacesClient googlePlacesClient,
                            PlacesUsageService placesUsageService) {
        this.shopAreaCacheService = shopAreaCacheService;
        this.googlePlacesClient = googlePlacesClient;
        this.placesUsageService = placesUsageService;
    }

    public TargetShop find(String shopId) {
        Optional<TargetShop> shop = shopId.startsWith(DiscoveredShop.PLACE_PREFIX)
                ? findPlace(shopId)
                : shopAreaCacheService.findShop(shopId).map(saved ->
                        new TargetShop(saved.sourceId(), saved.name(), saved.latitude(), saved.longitude()));
        return shop.orElseThrow(() -> new ApiException(ErrorCode.SHOP_NOT_FOUND));
    }

    private Optional<TargetShop> findPlace(String shopId) {
        String placeId = shopId.substring(DiscoveredShop.PLACE_PREFIX.length());
        if (!PLACE_ID.matcher(placeId).matches()) {
            return Optional.empty();
        }
        if (!placesUsageService.tryUse()) {
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
        try {
            return googlePlacesClient.findPlace(placeId)
                    .map(place -> new TargetShop(shopId, place.name(), place.latitude(), place.longitude()));
        } catch (RestClientException e) {
            logger.warn("Could not read the details of a place: {}", e.getMessage());
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
    }
}
