package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.model.ShopTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebSearchServiceTest {

    private static final ShopTypes HARDWARE = new ShopTypes(
            true, List.of("shop=hardware"), List.of("hardware_store"), List.of());
    private static final ShopTypes FOOD = new ShopTypes(
            true, List.of("shop=supermarket"), List.of("supermarket"), List.of("supermarket"));
    private static final ShopTypes GENERIC = new ShopTypes(
            true, List.of("shop=general"), List.of("store"), List.of());

    @Mock
    private GooglePlacesClient googlePlacesClient;

    @Mock
    private ProductCategoryService productCategoryService;

    @Mock
    private TaxonomyService taxonomyService;

    @Mock
    private PhysicalStoreDiscoveryService physicalStoreDiscoveryService;

    @InjectMocks
    private WebSearchServiceImp webSearchService;

    private void givenProduct(String product, ShopTypes shopTypes) {
        when(productCategoryService.findTaxonomyId(product)).thenReturn(Optional.of("category-of-" + product));
        when(taxonomyService.resolveShopTypes("category-of-" + product)).thenReturn(shopTypes);
    }

    @Test
    void findShopLocations_shouldUseKnownCategory_whenPresent() {
        //ARRANGE
        givenProduct("ciocan", HARDWARE);
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), 44.4, 26.1)).thenReturn(List.of(
                new Place("1", "Dedeman", 44.4, 26.1),
                new Place("2", "Leroy Merlin", 44.41, 26.11)));

        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("ciocan", 44.4, 26.1);

        //ASSERT
        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("Dedeman", result.get(0).name());
        assertEquals(44.4, result.get(0).latitude());
        assertEquals(26.1, result.get(0).longitude());
        assertEquals("Leroy Merlin", result.get(1).name());

        verify(googlePlacesClient).findNearbyPlaces(List.of("hardware_store"), 44.4, 26.1);
    }

    @Test
    void findShopLocations_shouldFallbackToGenericStore_whenCategoryUnknown() {
        //ARRANGE
        when(productCategoryService.findTaxonomyId("unobtainium")).thenReturn(Optional.empty());
        when(taxonomyService.resolveShopTypes("na")).thenReturn(GENERIC);

        //ACT
        webSearchService.findShopLocations("unobtainium", 44.4, 26.1);

        //ASSERT
        verify(googlePlacesClient).findNearbyPlaces(List.of("store"), 44.4, 26.1);
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenCoordinatesMissing() {
        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("ciocan", null, null);

        //ASSERT
        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(googlePlacesClient, never()).findNearbyPlaces(anyList(), anyDouble(), anyDouble());
        verify(productCategoryService, never()).findTaxonomyId(anyString());
    }

    @Test
    void findShopLocations_shouldQueryAllTypesTogetherAndEveryKeyword_andMergeDedupedResults() {
        givenProduct("bere", new ShopTypes(
                true, List.of("shop=alcohol"), List.of("liquor_store", "supermarket"), List.of("bauturi")));
        when(googlePlacesClient.findNearbyPlaces(List.of("liquor_store", "supermarket"), 44.4, 26.1))
                .thenReturn(List.of(
                        new Place("1", "Kaufland", 44.4, 26.1),
                        new Place("2", "Mega Image", 44.41, 26.11),
                        new Place("3", "Mega Image", 44.43, 26.13)));
        when(googlePlacesClient.findNearbyPlacesByKeyword("bauturi", 44.4, 26.1)).thenReturn(List.of(
                new Place("2", "Mega Image", 44.41, 26.11),
                new Place("4", "Penny", 44.42, 26.12)));

        List<DiscoveredShop> result = webSearchService.findShopLocations("bere", 44.4, 26.1);

        assertEquals(List.of("place:1", "place:2", "place:3", "place:4"),
                result.stream().map(DiscoveredShop::identityKey).toList());
        verifyNoMoreInteractions(googlePlacesClient);
    }

    @Test
    void findShopLocations_shouldNotCallAnySource_whenCategoryIsNotSearchable() {
        givenProduct("abonament", new ShopTypes(false, List.of(), List.of(), List.of()));

        List<DiscoveredShop> result = webSearchService.findShopLocations("abonament", 44.4, 26.1);

        assertTrue(result.isEmpty());
        verifyNoInteractions(googlePlacesClient, physicalStoreDiscoveryService);
    }

    @Test
    void findShopLocations_shouldOnlySearchByKeyword_whenCategoryHasNoPlacesTypes() {
        givenProduct("caiet", new ShopTypes(
                true, List.of("shop=stationery"), List.of(), List.of("papetarie")));

        webSearchService.findShopLocations("caiet", 44.4, 26.1);

        verify(googlePlacesClient).findNearbyPlacesByKeyword("papetarie", 44.4, 26.1);
        verifyNoMoreInteractions(googlePlacesClient);
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenZeroResults() {
        givenProduct("lapte", FOOD);

        assertTrue(webSearchService.findShopLocations("lapte", 44.4, 26.1).isEmpty());
    }

    @Test
    void findShopLocations_shouldKeepTheOtherSources_whenOneRequestFails() {
        givenProduct("lapte", FOOD);
        when(googlePlacesClient.findNearbyPlaces(List.of("supermarket"), 44.4, 26.1))
                .thenThrow(new RuntimeException("403 Forbidden"));
        when(googlePlacesClient.findNearbyPlacesByKeyword("supermarket", 44.4, 26.1))
                .thenReturn(List.of(new Place("1", "Penny", 44.42, 26.12)));
        when(physicalStoreDiscoveryService.findNearby(List.of("shop=supermarket"), 44.4, 26.1)).thenReturn(List.of(
                new PhysicalStoreCandidate("osm:node:1", "Alimentara", 44.401, 26.101,
                        "supermarket", "openstreetmap")));

        List<DiscoveredShop> result = webSearchService.findShopLocations("lapte", 44.4, 26.1);

        assertEquals(List.of("place:1", "osm:node:1"),
                result.stream().map(DiscoveredShop::identityKey).toList());
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenFindNearbyPlacesThrows() {
        //ARRANGE
        givenProduct("lapte", FOOD);
        when(googlePlacesClient.findNearbyPlaces(anyList(), anyDouble(), anyDouble()))
                .thenThrow(new RuntimeException("Network Error"));

        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("lapte", 44.4, 26.1);

        //ASSERT
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenNullOrBlankProduct() {
        //ACT
        List<DiscoveredShop> resultsForNull = webSearchService.findShopLocations(null, 44.4, 26.1);
        List<DiscoveredShop> resultsForBlank = webSearchService.findShopLocations("  ", 44.4, 26.1);

        //ASSERT
        assertNotNull(resultsForNull);
        assertTrue(resultsForNull.isEmpty());
        assertNotNull(resultsForBlank);
        assertTrue(resultsForBlank.isEmpty());

        verify(googlePlacesClient, never()).findNearbyPlaces(anyList(), anyDouble(), anyDouble());
    }

    @Test
    void findShopLocations_shouldIncludeSmallPhysicalStoresFromOpenStreetMap() {
        givenProduct("cuie", HARDWARE);
        when(physicalStoreDiscoveryService.findNearby(List.of("shop=hardware"), 44.4, 26.1)).thenReturn(List.of(
                new PhysicalStoreCandidate("osm:node:42", "Feroneria din cartier", 44.401, 26.101,
                        "hardware", "openstreetmap")
        ));

        List<DiscoveredShop> result = webSearchService.findShopLocations("cuie", 44.4, 26.1);

        assertEquals(1, result.size());
        assertEquals("Feroneria din cartier", result.get(0).name());
        assertEquals("osm:node:42", result.get(0).identityKey());
        assertEquals("openstreetmap", result.get(0).source());
        assertEquals("CATEGORY_MATCH", result.get(0).matchConfidence());
    }

    @Test
    void findShopLocations_shouldDeduplicateSameBranchAcrossPlacesAndOpenStreetMap() {
        givenProduct("cuie", HARDWARE);
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), 44.4, 26.1))
                .thenReturn(List.of(new Place("google-1", "Feroneria Centrală", 44.401, 26.101)));
        when(physicalStoreDiscoveryService.findNearby(List.of("shop=hardware"), 44.4, 26.1)).thenReturn(List.of(
                new PhysicalStoreCandidate("osm:node:42", "Feroneria Centrală", 44.40102, 26.10102,
                        "hardware", "openstreetmap")
        ));

        List<DiscoveredShop> result = webSearchService.findShopLocations("cuie", 44.4, 26.1);

        assertEquals(1, result.size());
        assertEquals("place:google-1", result.get(0).identityKey());
    }

    @Test
    void findShopLocations_shouldDeduplicateSameBranch_whenSourcesSpellTheNameDifferently() {
        givenProduct("paine", FOOD);
        when(googlePlacesClient.findNearbyPlaces(List.of("supermarket"), 44.456, 26.073)).thenReturn(List.of(
                new Place("google-1", "SuperMercato - Magazin Italian Banu Manta", 44.4525542, 26.0722544)));
        when(physicalStoreDiscoveryService.findNearby(List.of("shop=supermarket"), 44.456, 26.073)).thenReturn(List.of(
                new PhysicalStoreCandidate("osm:node:1", "SuperMercato", 44.4525, 26.0723,
                        "supermarket", "openstreetmap")
        ));

        List<DiscoveredShop> result = webSearchService.findShopLocations("paine", 44.456, 26.073);

        assertEquals(1, result.size());
        assertEquals("place:google-1", result.get(0).identityKey());
    }

    // Real pairs seen within 75 m of each other near Piața Domenii on 2026-11-04.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "SuperMercato - Magazin Italian Banu Manta | SuperMercato",
            "Băcănia János Bácsi                       | Băcănia Janos Bacsi",
            "Berezka store & cuisine                   | Berezka",
            "KJ Center 1 - Banu Manta                  | KJ Center",
            "Profi Go                                  | Profi City",
            "Țone. Lu-jo                               | Angela Costina. Lu-Jo",
            "Shop & Go                                 | Shop&Go",
    })
    void namesOverlap_shouldMatchSameShopSpelledDifferently(String first, String second) {
        assertTrue(webSearchService.namesOverlap(first, second));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Carrefour Express | Mic magazin",
            "Carrefour Express | Băcănia János Bácsi",
            "Mega Image        | PENNY",
            "Mega Image        | Shop & Go",
            "MyAuchan          | Magazin alimentar",
            "BRADI CRISS MARKET| Minimarket",
            "Total Cris Com    | KJ Center",
            "Shop&Go           | La Doi Pași Extra",
            "Alegro Market     | Băcănia Gramador",
            "Mega Image        | CARMANGERIA TITULESCU / CARNE DIN ROMANIA",
    })
    void namesOverlap_shouldNotMatchDifferentNeighbouringShops(String first, String second) {
        assertFalse(webSearchService.namesOverlap(first, second));
    }
}
