package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.model.MainCategory;
import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ProductAvailability;
import com.buybeacon.backend.model.PublicStore;
import com.buybeacon.backend.model.StoreProduct;
import com.buybeacon.backend.repository.StoreProductRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CompanyShopService {

    static final int RADIUS_METERS = 2_000;
    static final int MAX_LOW_STOCK = 5;
    static final int MAX_CHOSEN_STORES = 10;

    private static final double METERS_PER_DEGREE = 111_000;
    private static final String SOURCE = "company";
    private static final String CATEGORY_MATCH = "CATEGORY_MATCH";
    private static final Set<String> MAIN_CATEGORIES = Arrays.stream(MainCategory.values())
            .map(MainCategory::getTaxonomyId).collect(Collectors.toUnmodifiableSet());

    private final StoreRepository storeRepository;
    private final StoreProductRepository productRepository;
    private final ProductCategoryService productCategoryService;
    private final CategorySearchService categorySearchService;
    private final ProductMatcher productMatcher;
    private final AppSettingsService appSettingsService;
    private final Clock clock;

    public CompanyShopService(StoreRepository storeRepository,
                              StoreProductRepository productRepository,
                              ProductCategoryService productCategoryService,
                              CategorySearchService categorySearchService,
                              ProductMatcher productMatcher,
                              AppSettingsService appSettingsService,
                              Clock clock) {
        this.storeRepository = storeRepository;
        this.productRepository = productRepository;
        this.productCategoryService = productCategoryService;
        this.categorySearchService = categorySearchService;
        this.productMatcher = productMatcher;
        this.appSettingsService = appSettingsService;
        this.clock = clock;
    }

    public List<CompanyShop> findShops(
            List<String> products, Map<String, String> categories, Double latitude, Double longitude) {
        return findShops(products, names -> categories, List.of(), latitude, longitude);
    }

    public List<CompanyShop> findShops(
            List<String> products, List<String> chosenShopIds, Double latitude, Double longitude) {
        return findShops(products, productCategoryService::findTaxonomyIds, chosenShopIds, latitude, longitude);
    }

    private List<CompanyShop> findShops(
            List<String> products, Function<List<String>, Map<String, String>> findCategories,
            List<String> chosenShopIds, Double latitude, Double longitude) {
        List<String> names = products.stream().filter(name -> name.length() <= ProductNames.MAX_LENGTH).toList();
        if (names.isEmpty()) {
            return List.of();
        }
        ChosenShops chosen = ChosenShops.of(chosenShopIds);
        Set<Long> storeIds = new HashSet<>(findStoreIds(chosen));
        boolean hasPlace = latitude != null && longitude != null;
        if (hasPlace) {
            storeIds.addAll(findNearbyStoreIds(latitude, longitude));
        }
        Map<PublicStore, List<StoreProduct>> productsByStore = productRepository.findPublicProducts(storeIds);
        if (productsByStore.isEmpty()) {
            return List.of();
        }

        Map<String, ProductMatcher.Product> wanted = findWanted(names, findCategories.apply(names));
        StockAge stockAge = new StockAge(clock.instant(),
                Duration.ofHours(appSettingsService.number(NumberSetting.LOW_STOCK_HOURS)),
                Duration.ofHours(appSettingsService.number(NumberSetting.HIGH_STOCK_HOURS)));

        List<CompanyShop> shops = new ArrayList<>();
        productsByStore.forEach((store, sold) -> {
            Map<String, ProductAvailability> available =
                    findAvailable(wanted, sold, stockAge.within(store.stockDays()));
            if (chosen.contains(store) || hasPlace && !available.isEmpty()
                    && isNearby(store.latitude(), store.longitude(), latitude, longitude)) {
                shops.add(new CompanyShop(Store.OWN_ID_PREFIX + store.id(), toShop(store), available));
            }
        });
        return shops;
    }

    public Map<String, DiscoveredShop> findApprovedPlaces(Collection<String> shopIds) {
        return shopIds.isEmpty() ? Map.of() : storeRepository.findPublicStores(shopIds).stream()
                .collect(Collectors.toMap(PublicStore::shopId, this::toShop));
    }

    private Map<String, ProductMatcher.Product> findWanted(List<String> names, Map<String, String> saved) {
        Map<String, String> categories = new HashMap<>(saved);
        categories.values().removeIf(TaxonomyServiceImp.GENERIC_CATEGORY::equals);
        List<String> broad = names.stream()
                .filter(name -> isBroad(categories.getOrDefault(name, "")))
                .toList();
        categorySearchService.findBestCategories(broad).forEach((name, category) -> categories.merge(
                name, category, (chosen, found) -> mayContain(chosen, found) ? found : chosen));
        categorySearchService.findCategoriesByName(broad).forEach(categories::putIfAbsent);

        Map<String, ProductMatcher.Product> wanted = new LinkedHashMap<>();
        names.forEach(name -> wanted.put(name, productMatcher.wantedProduct(name, categories.get(name))));
        return wanted;
    }

    private boolean isBroad(String category) {
        return !category.contains("-") || MAIN_CATEGORIES.contains(category);
    }

    private boolean mayContain(String mainCategory, String category) {
        return mainCategory.equals(PlacesCategory.SUPERMARKET.getTaxonomyId())
                || category.startsWith(mainCategory + "-");
    }

    private List<Long> findStoreIds(ChosenShops chosen) {
        return chosen.mapIds().isEmpty() && chosen.ownIds().isEmpty()
                ? List.of()
                : storeRepository.findIdsWithPublicProducts(
                        chosen.mapIds(), chosen.ownIds(), Limit.of(MAX_CHOSEN_STORES));
    }

    private List<Long> findNearbyStoreIds(double latitude, double longitude) {
        double latitudeRange = RADIUS_METERS / METERS_PER_DEGREE;
        return storeRepository.findStoresWithPublicProducts(latitude - latitudeRange, latitude + latitudeRange).stream()
                .filter(store -> isNearby(
                        store.getDetails().latitude(), store.getDetails().longitude(), latitude, longitude))
                .map(Store::getId)
                .toList();
    }

    private boolean isNearby(double storeLatitude, double storeLongitude, double latitude, double longitude) {
        return CityBoundary.distance(latitude, longitude, storeLatitude, storeLongitude) <= RADIUS_METERS;
    }

    private Map<String, ProductAvailability> findAvailable(
            Map<String, ProductMatcher.Product> wanted, List<StoreProduct> sold, StockAge stockAge) {
        Map<String, ProductAvailability> available = new LinkedHashMap<>();
        for (StoreProduct storeProduct : sold) {
            ProductMatcher.Product product =
                    productMatcher.soldProduct(
                            storeProduct.normalizedName(), storeProduct.categoryId(), storeProduct.categoryChosen());
            wanted.forEach((name, wantedProduct) -> {
                if (productMatcher.matches(wantedProduct, product)) {
                    available.merge(name, stockAge.availability(storeProduct), ProductAvailability::or);
                }
            });
        }
        return available;
    }

    private DiscoveredShop toShop(PublicStore store) {
        String shopId = store.shopId() == null ? Store.OWN_ID_PREFIX + store.id() : store.shopId();
        String placeId = shopId.startsWith(DiscoveredShop.PLACE_PREFIX)
                ? shopId.substring(DiscoveredShop.PLACE_PREFIX.length())
                : shopId;
        return new DiscoveredShop(
                store.name(), store.latitude(), store.longitude(), placeId, SOURCE, CATEGORY_MATCH);
    }

    private record ChosenShops(List<String> mapIds, List<Long> ownIds) {

        static ChosenShops of(List<String> shopIds) {
            return new ChosenShops(
                    shopIds.stream().filter(ShopIds::isValid).toList(),
                    shopIds.stream().flatMap(shopId -> ShopIds.companyStoreId(shopId).stream()).toList());
        }

        boolean contains(PublicStore store) {
            return ownIds.contains(store.id()) || store.shopId() != null && mapIds.contains(store.shopId());
        }
    }

    private record StockAge(Instant now, Duration lowStockAge, Duration highStockAge) {

        StockAge within(Integer days) {
            return days == null ? this : new StockAge(now, lowStockAge, Duration.ofDays(days));
        }

        ProductAvailability availability(StoreProduct product) {
            if (product.stock() == null || product.stock() == 0) {
                return ProductAvailability.SOLD_HERE;
            }
            boolean isLow = product.stock() <= MAX_LOW_STOCK;
            if (product.updatedAt().plus(isLow ? lowStockAge : highStockAge).isAfter(now)) {
                return ProductAvailability.IN_STOCK;
            }
            return isLow ? ProductAvailability.SOLD_HERE : ProductAvailability.OLD_STOCK;
        }
    }
}
