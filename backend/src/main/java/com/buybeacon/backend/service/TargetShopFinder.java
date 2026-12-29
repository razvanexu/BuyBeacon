package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.entity.TargetShop;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class TargetShopFinder {

    private static final Logger logger = LoggerFactory.getLogger(TargetShopFinder.class);

    private final ShopAreaCacheService shopAreaCacheService;
    private final GooglePlacesClient googlePlacesClient;
    private final PlacesUsageService placesUsageService;
    private final StoreRepository storeRepository;

    public TargetShopFinder(ShopAreaCacheService shopAreaCacheService,
                            GooglePlacesClient googlePlacesClient,
                            PlacesUsageService placesUsageService,
                            StoreRepository storeRepository) {
        this.shopAreaCacheService = shopAreaCacheService;
        this.googlePlacesClient = googlePlacesClient;
        this.placesUsageService = placesUsageService;
        this.storeRepository = storeRepository;
    }

    public TargetShop find(String shopId) {
        Optional<TargetShop> shop = shopId.startsWith(DiscoveredShop.PLACE_PREFIX)
                ? findPlace(shopId)
                : shopAreaCacheService.findShop(shopId).map(saved ->
                        new TargetShop(saved.sourceId(), saved.name(), saved.latitude(), saved.longitude()));
        return shop.orElseThrow(() -> new ApiException(ErrorCode.SHOP_NOT_FOUND));
    }

    public TargetShop findOrReuse(String shopId, List<TargetShop> saved) {
        Optional<TargetShop> reusable = saved.stream().filter(this::isWaitingForReview).findFirst()
                .or(() -> saved.stream().filter(this::isFromPlaces).findFirst());
        if (reusable.isPresent()) {
            return reusable.get();
        }
        try {
            return find(shopId);
        } catch (ApiException e) {
            return saved.stream().findFirst().orElseThrow(() -> e);
        }
    }

    private boolean isWaitingForReview(TargetShop saved) {
        return saved.getStoreId() != null
                && storeRepository.existsByIdAndStatusAndCompanyEnabledTrue(saved.getStoreId(), StoreStatus.PENDING);
    }

    private boolean isFromPlaces(TargetShop saved) {
        return saved.getStoreId() == null && saved.getShopId().startsWith(DiscoveredShop.PLACE_PREFIX);
    }

    public boolean isCompanyStore(String shopId) {
        return ShopIds.companyStoreId(shopId).isPresent()
                || storeRepository.existsByApprovedShopIdAndCompanyEnabledTrue(shopId);
    }

    public Optional<TargetShop> findForUpdate(String shopId, Optional<TargetShop> mapShop) {
        List<Long> storeIds = Stream.concat(
                ShopIds.companyStoreId(shopId).stream(), mapShop.map(TargetShop::getStoreId).stream()).toList();
        List<Store> stores = storeRepository.findByShopIdOrIdsForUpdate(shopId, storeIds);
        return stores.stream()
                .filter(store -> shopId.equals(store.getShopId()) || shopId.equals(store.getOwnId()))
                .filter(Store::isPublic)
                .findFirst()
                .map(Store::toTargetShop)
                .or(() -> mapShop.flatMap(shop -> refresh(shop, stores)));
    }

    private Optional<TargetShop> refresh(TargetShop saved, List<Store> stores) {
        if (saved.getStoreId() == null) {
            return Optional.of(saved);
        }
        Optional<Store> store = stores.stream().filter(found -> found.getId().equals(saved.getStoreId())).findFirst();
        if (store.filter(Store::isPublic).isPresent()) {
            return store.map(Store::toTargetShop);
        }
        if (store.filter(Store::isWaitingForReview).isPresent()) {
            return Optional.of(saved);
        }
        return ShopIds.companyStoreId(saved.getShopId()).isPresent() ? Optional.empty() : Optional.of(saved);
    }

    private Optional<TargetShop> findPlace(String shopId) {
        if (!ShopIds.isValid(shopId)) {
            return Optional.empty();
        }
        String placeId = shopId.substring(DiscoveredShop.PLACE_PREFIX.length());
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
