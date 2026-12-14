package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.model.ShopTypes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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

    private final ObjectMapper objectMapper = new ObjectMapper();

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
    void findShopLocations_shouldUseKnownCategory_whenPresent() throws Exception {
        //ARRANGE
        givenProduct("ciocan", HARDWARE);
        JsonNode response = objectMapper.readTree(
                "{\"status\":\"OK\",\"results\":["
                        + "{\"name\":\"Dedeman\",\"geometry\":{\"location\":{\"lat\":44.4,\"lng\":26.1}}},"
                        + "{\"name\":\"Leroy Merlin\",\"geometry\":{\"location\":{\"lat\":44.41,\"lng\":26.11}}}"
                        + "]}"
        );
        when(googlePlacesClient.findNearbyPlaces("hardware_store", 44.4, 26.1)).thenReturn(response);

        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("ciocan", 44.4, 26.1);

        //ASSERT
        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("Dedeman", result.get(0).name());
        assertEquals(44.4, result.get(0).latitude());
        assertEquals(26.1, result.get(0).longitude());
        assertEquals("Leroy Merlin", result.get(1).name());

        verify(googlePlacesClient).findNearbyPlaces("hardware_store", 44.4, 26.1);
    }

    @Test
    void findShopLocations_shouldFallbackToGenericStore_whenCategoryUnknown() throws Exception {
        //ARRANGE
        when(productCategoryService.findTaxonomyId("unobtainium")).thenReturn(Optional.empty());
        when(taxonomyService.resolveShopTypes("na")).thenReturn(GENERIC);
        JsonNode response = objectMapper.readTree("{\"status\":\"OK\",\"results\":[]}");
        when(googlePlacesClient.findNearbyPlaces("store", 44.4, 26.1)).thenReturn(response);

        //ACT
        webSearchService.findShopLocations("unobtainium", 44.4, 26.1);

        //ASSERT
        verify(googlePlacesClient).findNearbyPlaces("store", 44.4, 26.1);
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenCoordinatesMissing() {
        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("ciocan", null, null);

        //ASSERT
        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(googlePlacesClient, never()).findNearbyPlaces(anyString(), anyDouble(), anyDouble());
        verify(productCategoryService, never()).findTaxonomyId(anyString());
    }

    @Test
    void findShopLocations_shouldQueryEveryMappedTypeAndKeyword_andMergeDedupedResults() throws Exception {
        givenProduct("bere", new ShopTypes(
                true, List.of("shop=alcohol"), List.of("liquor_store", "supermarket"), List.of("bauturi")));
        when(googlePlacesClient.findNearbyPlaces("liquor_store", 44.4, 26.1)).thenReturn(objectMapper.readTree("""
                {"status":"OK","results":[
                  {"name":"Kaufland","place_id":"1","geometry":{"location":{"lat":44.4,"lng":26.1}}},
                  {"name":"Mega Image","place_id":"2","geometry":{"location":{"lat":44.41,"lng":26.11}}}
                ]}
                """));
        when(googlePlacesClient.findNearbyPlaces("supermarket", 44.4, 26.1)).thenReturn(objectMapper.readTree("""
                {"status":"OK","results":[
                  {"name":"Mega Image","place_id":"2","geometry":{"location":{"lat":44.41,"lng":26.11}}},
                  {"name":"Mega Image","place_id":"3","geometry":{"location":{"lat":44.43,"lng":26.13}}}
                ]}
                """));
        when(googlePlacesClient.findNearbyPlacesByKeyword("bauturi", 44.4, 26.1)).thenReturn(objectMapper.readTree("""
                {"status":"OK","results":[
                  {"name":"Penny","place_id":"4","geometry":{"location":{"lat":44.42,"lng":26.12}}}
                ]}
                """));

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
    void findShopLocations_shouldReturnEmptyList_whenZeroResults() throws Exception {
        //ARRANGE
        givenProduct("lapte", FOOD);
        JsonNode response = objectMapper.readTree("{\"status\":\"ZERO_RESULTS\",\"results\":[]}");
        when(googlePlacesClient.findNearbyPlaces(anyString(), anyDouble(), anyDouble())).thenReturn(response);

        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("lapte", 44.4, 26.1);

        //ASSERT
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenApiErrorStatus() throws Exception {
        //ARRANGE
        givenProduct("lapte", FOOD);
        JsonNode response = objectMapper.readTree("{\"status\":\"REQUEST_DENIED\"}");
        when(googlePlacesClient.findNearbyPlaces(anyString(), anyDouble(), anyDouble())).thenReturn(response);

        //ACT
        List<DiscoveredShop> result = webSearchService.findShopLocations("lapte", 44.4, 26.1);

        //ASSERT
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void findShopLocations_shouldReturnEmptyList_whenFindNearbyPlacesThrows() {
        //ARRANGE
        givenProduct("lapte", FOOD);
        when(googlePlacesClient.findNearbyPlaces(anyString(), anyDouble(), anyDouble()))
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

        verify(googlePlacesClient, never()).findNearbyPlaces(anyString(), anyDouble(), anyDouble());
    }

    @Test
    void findShopLocations_shouldIncludeSmallPhysicalStoresFromOpenStreetMap() throws Exception {
        givenProduct("cuie", HARDWARE);
        when(googlePlacesClient.findNearbyPlaces("hardware_store", 44.4, 26.1))
                .thenReturn(objectMapper.readTree("{\"status\":\"ZERO_RESULTS\",\"results\":[]}"));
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
    void findShopLocations_shouldDeduplicateSameBranchAcrossPlacesAndOpenStreetMap() throws Exception {
        givenProduct("cuie", HARDWARE);
        when(googlePlacesClient.findNearbyPlaces("hardware_store", 44.4, 26.1)).thenReturn(objectMapper.readTree("""
                {"status":"OK","results":[
                  {"name":"Feroneria Centrală","place_id":"google-1",
                   "geometry":{"location":{"lat":44.401,"lng":26.101}}}
                ]}
                """));
        when(physicalStoreDiscoveryService.findNearby(List.of("shop=hardware"), 44.4, 26.1)).thenReturn(List.of(
                new PhysicalStoreCandidate("osm:node:42", "Feroneria Centrală", 44.40102, 26.10102,
                        "hardware", "openstreetmap")
        ));

        List<DiscoveredShop> result = webSearchService.findShopLocations("cuie", 44.4, 26.1);

        assertEquals(1, result.size());
        assertEquals("place:google-1", result.get(0).identityKey());
    }

    @Test
    void findShopLocations_shouldDeduplicateSameBranch_whenSourcesSpellTheNameDifferently() throws Exception {
        givenProduct("paine", FOOD);
        when(googlePlacesClient.findNearbyPlaces(anyString(), anyDouble(), anyDouble())).thenReturn(objectMapper.readTree("""
                {"status":"OK","results":[
                  {"name":"SuperMercato - Magazin Italian Banu Manta","place_id":"google-1",
                   "geometry":{"location":{"lat":44.4525542,"lng":26.0722544}}}
                ]}
                """));
        when(googlePlacesClient.findNearbyPlacesByKeyword(anyString(), anyDouble(), anyDouble()))
                .thenReturn(objectMapper.readTree("{\"status\":\"ZERO_RESULTS\",\"results\":[]}"));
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
