package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShopResponseDto;
import com.buybeacon.backend.model.ProductAvailability;
import com.buybeacon.backend.model.ShopTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.buybeacon.backend.model.ProductAvailability.IN_STOCK;
import static com.buybeacon.backend.model.ProductAvailability.SOLD_HERE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShopFinderServiceTest {

    @Mock
    private WebSearchService webSearchService;

    @Mock
    private ProductCategoryService productCategoryService;

    @Mock
    private TaxonomyService taxonomyService;

    @Mock
    private StoreChainService storeChainService;

    @Mock
    private CompanyShopService companyShopService;

    private ExecutorService executorService;
    private ShopFinderServiceImp shopFinderService;

    @BeforeEach
    void setUp() {
        // Single-threaded executor keeps test execution deterministic while still exercising
        // the same CompletableFuture-based code path used in production.
        executorService = Executors.newSingleThreadExecutor();
        shopFinderService = new ShopFinderServiceImp(webSearchService, productCategoryService, taxonomyService,
                storeChainService, companyShopService, executorService);
        lenient().when(productCategoryService.findTaxonomyIds(anyList()))
                .thenAnswer(invocation -> categories(invocation.getArgument(0)));
        lenient().when(taxonomyService.resolveShopTypes(anyString()))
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
        when(taxonomyService.resolveShopTypes("bread")).thenReturn(types("milk"));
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
    void theCategoriesAreReadOnceForTheMapAndTheStock() {
        List<String> products = List.of("milk", "yogurt", "nails", "gizmo");
        Map<String, String> categories = Map.of("milk", "food", "yogurt", "food", "nails", "tools");
        when(productCategoryService.findTaxonomyIds(products)).thenReturn(categories);

        shopFinderService.findShops(products, List.of(), 44.456, 26.073);

        verify(productCategoryService, times(1)).findTaxonomyIds(products);
        verifyNoMoreInteractions(productCategoryService);
        for (String category : List.of("food", "tools", "na")) {
            verify(taxonomyService, times(1)).resolveShopTypes(category);
            verify(webSearchService, times(1)).findShopLocations(types(category), 44.456, 26.073);
        }
        verify(companyShopService).findShops(products, categories, 44.456, 26.073);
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

    @Test
    void companyProductsAreAddedToTheShopFoundByCategory() {
        when(webSearchService.findShopLocations(types("milk"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Colț", 44.45, 26.05, "osm:node:1"),
                new DiscoveredShop("Penny", 44.46, 26.06, "osm:way:2")));
        when(companyShopService.findShops(List.of("milk", "nails"), categories(List.of("milk", "nails")), 44.456, 26.073)).thenReturn(List.of(
                companyShop("osm:node:1", "Firma", 44.4501, 26.0501, Map.of("nails", SOLD_HERE))));

        List<ShopResponseDto> result =
                shopFinderService.findShops(List.of("milk", "nails"), List.of(), 44.456, 26.073);

        assertEquals(2, result.size());
        assertEquals(List.of("milk", "nails"), shopNamed(result, "Colț").products());
        assertEquals(Map.of("nails", SOLD_HERE), shopNamed(result, "Colț").availability());
        assertEquals(44.4501, shopNamed(result, "Colț").latitude());
        assertEquals("openstreetmap", shopNamed(result, "Colț").source());
        assertEquals(Map.of(), shopNamed(result, "Penny").availability());
        assertEquals("store:7", shopNamed(result, "Colț").companyStoreId());
        assertNull(shopNamed(result, "Penny").companyStoreId());
    }

    @Test
    void companyStoreMissingFromTheSearchGetsItsOwnPin() {
        when(companyShopService.findShops(List.of("milk"), categories(List.of("milk")), 44.456, 26.073)).thenReturn(List.of(
                companyShop("store:7", "Băcănie", 44.45, 26.05, Map.of("milk", IN_STOCK)),
                companyShop("store:8", "Băcănie", 44.46, 26.06, Map.of("milk", SOLD_HERE))));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), 44.456, 26.073);

        assertEquals(2, result.size());
        assertEquals("company", result.getFirst().source());
        assertEquals("store:7", result.getFirst().shopId());
        assertEquals(Map.of("milk", IN_STOCK), result.getFirst().availability());
    }

    @ParameterizedTest
    @CsvSource({"branchA,osm:node:1", "osm:node:1,place:branchB", "osm:node:1,osm:node:2", "branchA,place:branchB",
            "osm:node:1,store:7"})
    void stockStaysOnTheStoreThatUploadedIt(String neighbourId, String companyShopId) {
        when(webSearchService.findShopLocations(types("milk"), 44.456, 26.073)).thenReturn(List.of(
                new DiscoveredShop("Mega Image", 44.45, 26.05, neighbourId)));
        when(companyShopService.findShops(List.of("milk"), categories(List.of("milk")), 44.456, 26.073)).thenReturn(List.of(
                companyShop(companyShopId, "Mega Image", 44.4501, 26.05, Map.of("milk", IN_STOCK))));

        List<ShopResponseDto> result = shopFinderService.findShops(List.of("milk"), List.of(), 44.456, 26.073);

        assertEquals(2, result.size());
        assertEquals(Map.of(), result.getFirst().availability());
        assertEquals(Map.of("milk", IN_STOCK), shopWithId(result, companyShopId).availability());
    }

    private static ShopResponseDto shopWithId(List<ShopResponseDto> shops, String shopId) {
        return shops.stream()
                .filter(shop -> shopId.equals(shop.shopId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(shopId + " should be in the list"));
    }

    private static CompanyShop companyShop(String shopId, String name, double latitude, double longitude,
                                           Map<String, ProductAvailability> products) {
        return new CompanyShop("store:7", new DiscoveredShop(
                name, latitude, longitude, shopId.replaceFirst("^place:", ""), "company", "CATEGORY_MATCH"), products);
    }

    private static Map<String, String> categories(List<String> products) {
        return products.stream().distinct().collect(Collectors.toMap(Function.identity(), Function.identity()));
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
