package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShopResponseDto;
import com.buybeacon.backend.model.ShopTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShopFinderServiceTest {

    @Mock
    private WebSearchService webSearchService;

    @Mock
    private ProductCategoryService productCategoryService;

    @Mock
    private StoreChainService storeChainService;

    private ExecutorService executorService;
    private ShopFinderServiceImp shopFinderService;

    @BeforeEach
    void setUp() {
        // Single-threaded executor keeps test execution deterministic while still exercising
        // the same CompletableFuture-based code path used in production.
        executorService = Executors.newSingleThreadExecutor();
        shopFinderService = new ShopFinderServiceImp(
                webSearchService, productCategoryService, storeChainService, executorService);
        lenient().when(productCategoryService.findShopTypes(anyString()))
                .thenAnswer(invocation -> types(invocation.getArgument(0)));
    }

    @AfterEach
    void tearDown() {
        executorService.shutdown();
    }

    @Test
    void findShops_shouldReturnDiscoveredShopsWithTheirCoordinatesAndEvidence() {
        when(webSearchService.findShopLocations(types("milk"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Carrefour Vitan", 44.4, 26.1, "place1"),
                new DiscoveredShop("Mic magazin", 44.457, 26.074, "osm:node:42")
        ));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), 44.456, 26.073);

        assertEquals(2, result.size());
        ShopResponseDto places = shopNamed(result, "Carrefour Vitan");
        assertEquals(44.4, places.latitude());
        assertEquals(26.1, places.longitude());
        assertEquals(List.of("milk"), places.products());
        assertEquals("google_places", places.source());
        assertEquals("CATEGORY_MATCH", places.matchConfidence());

        ShopResponseDto osm = shopNamed(result, "Mic magazin");
        assertEquals("openstreetmap", osm.source());
        assertEquals("CATEGORY_MATCH", osm.matchConfidence());
    }

    @Test
    void findShops_shouldMergeTheSameShopAcrossProducts() {
        when(webSearchService.findShopLocations(types("milk"), null, null)).thenReturn(List.of(
                new DiscoveredShop("Carrefour Vitan", 44.4, 26.1, "place1"),
                new DiscoveredShop("Mega Image Unirii", 44.42, 26.11, "place2")));
        when(webSearchService.findShopLocations(types("bread"), null, null)).thenReturn(List.of(
                new DiscoveredShop("Carrefour Vitan", 44.4, 26.1, "place1"),
                new DiscoveredShop("Lidl Discount", 44.45, 26.05, "place3")));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk", "bread"), List.of(), null, null);

        assertEquals(3, result.size(), "Should find 3 unique shops");
        assertEquals(List.of("milk", "bread"), shopNamed(result, "Carrefour Vitan").products());
        assertEquals(List.of("milk"), shopNamed(result, "Mega Image Unirii").products());
        assertEquals(List.of("bread"), shopNamed(result, "Lidl Discount").products());
    }

    @Test
    void findShops_shouldKeepSeparateBranchesThatShareADisplayName() {
        // Chains reuse the exact same name for many branches; identity is the place id, not the name.
        when(webSearchService.findShopLocations(types("milk"), null, null)).thenReturn(List.of(
                new DiscoveredShop("Mega Image", 44.40, 26.10, "branchA"),
                new DiscoveredShop("Mega Image", 44.41, 26.12, "branchB")));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), null, null);

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(s -> s.latitude() == 44.40 && s.longitude() == 26.10));
        assertTrue(result.stream().anyMatch(s -> s.latitude() == 44.41 && s.longitude() == 26.12));
    }

    @Test
    void findShops_shouldSkipCandidatesWithoutCoordinates() {
        when(webSearchService.findShopLocations(types("milk"), null, null)).thenReturn(List.of(
                new DiscoveredShop("Nameless location", null, null, null),
                new DiscoveredShop("Lidl Discount", 44.45, 26.05, "place3")));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), null, null);

        assertEquals(1, result.size());
        assertEquals("Lidl Discount", result.get(0).storeName());
    }

    @Test
    void findShops_shouldNeverReturnRetailerCatalogResults() {
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of(
                new DiscoveredShop("Carrefour Vitan", 44.4, 26.1, "place1"),
                new DiscoveredShop("Mic magazin", 44.457, 26.074, "osm:node:42")));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk", "bread"), List.of(), null, null);

        assertFalse(result.isEmpty());
        assertTrue(result.stream().noneMatch(s -> "retailer_catalog".equals(s.source())));
        assertTrue(result.stream().noneMatch(s -> "RETAILER_CATALOG".equals(s.matchConfidence())));
    }

    @Test
    void findShops_shouldReturnEmptyList_whenNothingIsFound() {
        when(webSearchService.findShopLocations(types("milk"), null, null)).thenReturn(Collections.emptyList());

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), null, null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void findShops_shouldReturnEmptyList_whenThereAreNoProductsAndNoChains() {
        List<ShopResponseDto> resultForEmpty = shopFinderService.findShops(Collections.emptyList(), List.of(), null, null);

        assertNotNull(resultForEmpty);
        assertTrue(resultForEmpty.isEmpty(), "Should return an empty list for an empty product input");
        verify(webSearchService, never()).findShopLocations(any(), any(), any());
    }

    @Test
    void findShops_shouldSearchOnceForProductsWithTheSameShopTypes() {
        when(productCategoryService.findShopTypes("bread")).thenReturn(types("milk"));
        when(webSearchService.findShopLocations(types("milk"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Lidl Discount", 44.45, 26.05, "place3")));
        when(webSearchService.findShopLocations(types("nails"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Lidl Discount", 44.45, 26.05, "place3")));

        List<ShopResponseDto> result =
                shopFinderService.findShops(List.of("milk", "nails", "bread", "milk"), List.of(), 44.456, 26.073);

        assertEquals(List.of("milk", "nails", "bread"), shopNamed(result, "Lidl Discount").products());
        verify(webSearchService, times(1)).findShopLocations(types("milk"), 44.456, 26.073);
        verify(webSearchService, times(1)).findShopLocations(types("nails"), 44.456, 26.073);
        verifyNoMoreInteractions(webSearchService);
    }

    @Test
    void chainShopsAreMergedWithTheShopsFoundByCategory() {
        when(webSearchService.findShopLocations(types("milk"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Lidl", 44.45, 26.05, "osm:way:1"),
                new DiscoveredShop("Penny", 44.46, 26.06, "osm:way:2")));
        when(storeChainService.findShops(List.of("lidl"), 44.456, 26.073)).thenReturn(List.of(
                new ChainShop("lidl", new DiscoveredShop("Lidl", 44.45, 26.05, "osm:way:1")),
                new ChainShop("lidl", new DiscoveredShop("Lidl Nord", 44.47, 26.07, "osm:way:3"))));

        List<ShopResponseDto> result =
                shopFinderService.findShops(List.of("milk"), List.of("lidl"), 44.456, 26.073);

        assertEquals(3, result.size());
        assertEquals("lidl", shopNamed(result, "Lidl").chainId());
        assertEquals(List.of("milk"), shopNamed(result, "Lidl").products());
        assertEquals("CATEGORY_MATCH", shopNamed(result, "Lidl").matchConfidence());
        assertNull(shopNamed(result, "Penny").chainId());
        assertEquals("lidl", shopNamed(result, "Lidl Nord").chainId());
        assertEquals(List.of(), shopNamed(result, "Lidl Nord").products());
        assertEquals("CHAIN_MATCH", shopNamed(result, "Lidl Nord").matchConfidence());
    }

    @Test
    void chainsCanBeSearchedWithoutProducts() {
        when(storeChainService.findShops(List.of("lidl"), 44.456, 26.073)).thenReturn(List.of(
                new ChainShop("lidl", new DiscoveredShop("Lidl", 44.45, 26.05, "osm:way:1"))));

        assertEquals(1, shopFinderService.findShops(List.of(), List.of("lidl"), 44.456, 26.073).size());

        verifyNoInteractions(webSearchService);
    }

    private static ShopTypes types(String name) {
        return new ShopTypes(true, List.of("shop=" + name), List.of(), List.of());
    }

    private static ShopResponseDto shopNamed(List<ShopResponseDto> shops, String name) {
        return shops.stream()
                .filter(s -> s.storeName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " should be in the list"));
    }
}
