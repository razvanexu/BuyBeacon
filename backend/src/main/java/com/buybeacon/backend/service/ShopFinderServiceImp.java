package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShopResponseDto;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ProductAvailability;
import com.buybeacon.backend.model.ShopTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
public class ShopFinderServiceImp implements ShopFinderService {
    private static final Logger logger = LoggerFactory.getLogger(ShopFinderServiceImp.class);

    private static final String CHAIN_MATCH = "CHAIN_MATCH";

    private final WebSearchService webSearchService;
    private final ProductCategoryService productCategoryService;
    private final TaxonomyService taxonomyService;
    private final StoreChainService storeChainService;
    private final CompanyShopService companyShopService;
    private final ExecutorService scrapingExecutor;

    public ShopFinderServiceImp(WebSearchService webSearchService,
                                ProductCategoryService productCategoryService,
                                TaxonomyService taxonomyService,
                                StoreChainService storeChainService,
                                CompanyShopService companyShopService,
                                @Qualifier("scrapingExecutor") ExecutorService scrapingExecutor) {
        this.webSearchService = webSearchService;
        this.productCategoryService = productCategoryService;
        this.taxonomyService = taxonomyService;
        this.storeChainService = storeChainService;
        this.companyShopService = companyShopService;
        this.scrapingExecutor = scrapingExecutor;
    }

    @Override
    public List<ShopResponseDto> findShops(
            List<String> products, List<String> chainIds, Double latitude, Double longitude) {
        if (products.isEmpty() && chainIds.isEmpty()) {
            logger.warn("findShops called without products and chains");
            return Collections.emptyList();
        }

        Map<String, String> categories = productCategoryService.findTaxonomyIds(products);
        Map<String, ShopTypes> typesByCategory = new HashMap<>();
        Map<String, ShopTypes> typesByProduct = new LinkedHashMap<>();
        products.forEach(product -> typesByProduct.put(product, typesByCategory.computeIfAbsent(
                categories.getOrDefault(product, PlacesCategory.STORE.getTaxonomyId()),
                taxonomyService::resolveShopTypes)));

        Map<ShopTypes, CompletableFuture<List<DiscoveredShop>>> searches = new LinkedHashMap<>();
        for (ShopTypes shopTypes : typesByProduct.values()) {
            searches.computeIfAbsent(shopTypes, types -> CompletableFuture.supplyAsync(
                    () -> webSearchService.findShopLocations(types, latitude, longitude), scrapingExecutor));
        }

        CompletableFuture<List<ChainShop>> chainSearch = chainIds.isEmpty()
                ? CompletableFuture.completedFuture(List.of())
                : CompletableFuture.supplyAsync(
                        () -> storeChainService.findShops(chainIds, latitude, longitude), scrapingExecutor);

        List<CompanyShop> companyShops = companyShopService.findShops(products, categories, latitude, longitude);

        // Group discoveries by shop identity (Places place_id / OSM id, across all products) --
        // NOT by name, since chains like Mega Image/Carrefour Express/Froo reuse the exact same
        // display name across dozens of distinct physical branches in the same city; keying by
        // name alone would silently collapse separate nearby branches into a single pin.
        Map<String, List<String>> shopKeyToProducts = new LinkedHashMap<>();
        Map<String, DiscoveredShop> shopByKey = new LinkedHashMap<>();
        for (Map.Entry<String, ShopTypes> entry : typesByProduct.entrySet()) {
            String product = entry.getKey();
            for (DiscoveredShop shop : searches.get(entry.getValue()).join()) {
                String key = shop.identityKey();
                shopKeyToProducts.computeIfAbsent(key, k -> new ArrayList<>()).add(product);
                shopByKey.putIfAbsent(key, shop);
            }
        }

        Map<String, String> chainIdByShopKey = new HashMap<>();
        for (ChainShop chainShop : chainSearch.join()) {
            String key = chainShop.shop().identityKey();
            chainIdByShopKey.put(key, chainShop.chainId());
            shopKeyToProducts.computeIfAbsent(key, k -> new ArrayList<>());
            shopByKey.putIfAbsent(key, chainShop.shop());
        }

        Map<String, Map<String, ProductAvailability>> availabilityByShopKey = new HashMap<>();
        Map<String, String> storeIdByShopKey = new HashMap<>();
        for (CompanyShop companyShop : companyShops) {
            String key = companyShop.shop().identityKey();
            shopByKey.merge(key, companyShop.shop(), DiscoveredShop::movedTo);
            availabilityByShopKey.put(key, companyShop.products());
            storeIdByShopKey.put(key, companyShop.storeId());
            List<String> shopProducts = shopKeyToProducts.computeIfAbsent(key, k -> new ArrayList<>());
            companyShop.products().keySet().stream()
                    .filter(product -> !shopProducts.contains(product))
                    .forEach(shopProducts::add);
        }

        List<ShopResponseDto> shops = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : shopKeyToProducts.entrySet()) {
            DiscoveredShop shop = shopByKey.get(entry.getKey());
            if (!shop.hasCoordinates()) {
                logger.warn("Skipping shop candidate '{}' without coordinates", shop.name());
                continue;
            }
            shops.add(new ShopResponseDto(shop.name(), shop.latitude(), shop.longitude(), entry.getValue(),
                    shop.source(), entry.getValue().isEmpty() ? CHAIN_MATCH : shop.matchConfidence(),
                    shop.shopId(), chainIdByShopKey.get(entry.getKey()),
                    availabilityByShopKey.getOrDefault(entry.getKey(), Map.of()),
                    storeIdByShopKey.get(entry.getKey())));
        }
        logger.info("Returning {} shops out of {} candidates: {}",
                shops.size(), shopKeyToProducts.size(), shops.stream().map(ShopResponseDto::storeName).toList());
        return shops;
    }

    @Override
    public List<ShopResponseDto> findStock(
            List<String> products, List<String> shopIds, Double latitude, Double longitude) {
        return companyShopService.findShops(products, shopIds, latitude, longitude).stream()
                .map(found -> new ShopResponseDto(found.shop().name(), found.shop().latitude(),
                        found.shop().longitude(), List.copyOf(found.products().keySet()), found.shop().source(),
                        found.shop().matchConfidence(), found.shop().shopId(), null, found.products(),
                        found.storeId()))
                .toList();
    }
}
