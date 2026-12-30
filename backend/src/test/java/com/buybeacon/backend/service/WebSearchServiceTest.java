package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.model.PlacesSearchStatistics;
import com.buybeacon.backend.model.ShopTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebSearchServiceTest {

    private static final double LATITUDE = 44.4;
    private static final double LONGITUDE = 26.1;
    private static final ShopTypes HARDWARE = new ShopTypes(
            true, List.of("shop=hardware"), List.of("hardware_store"), List.of());
    private static final ShopTypes DRINKS = new ShopTypes(
            true, List.of("shop=alcohol"), List.of("liquor_store", "supermarket"), List.of("bauturi"));

    @Mock
    private GooglePlacesClient googlePlacesClient;

    @Mock
    private PhysicalStoreDiscoveryService physicalStoreDiscoveryService;

    @Mock
    private PlacesUsageService placesUsageService;

    @Mock
    private AppSettingsService appSettingsService;

    @Mock
    private PlacesStatisticsService placesStatisticsService;

    @Mock
    private CompanyShopService companyShopService;

    @InjectMocks
    private WebSearchServiceImp webSearchService;

    @BeforeEach
    void setUp() {
        lenient().when(appSettingsService.number(NumberSetting.PLACES_MIN_OSM_SHOPS)).thenReturn(3);
        lenient().when(placesUsageService.tryUse()).thenReturn(true);
    }

    @Test
    void placesIsNotCalledWhenOsmHasEnoughShopsNearby() {
        givenOsmShops(HARDWARE, shopsAt(0.001, 3));

        assertEquals(3, search(HARDWARE).size());

        verifyNoInteractions(googlePlacesClient, placesUsageService);
    }

    @Test
    void placesIsCalledWhenOsmHasTooFewShops() {
        givenOsmShops(HARDWARE, shopsAt(0.001, 2));
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE))
                .thenReturn(List.of(new Place("1", "Dedeman", 44.41, 26.11)));

        List<DiscoveredShop> result = search(HARDWARE);

        assertEquals(List.of("osm:node:0", "osm:node:1", "place:1"), keys(result));
        assertEquals("openstreetmap", result.get(0).source());
        assertEquals("google_places", result.get(2).source());
        assertEquals("CATEGORY_MATCH", result.get(2).matchConfidence());
    }

    @Test
    void osmShopsFartherThanOneKilometreAreReturnedButNotCounted() {
        givenOsmShops(HARDWARE, shopsAt(0.0095, 3));

        assertEquals(3, search(HARDWARE).size());

        verify(googlePlacesClient).findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE);
    }

    @Test
    void placesIsCalledWhenOsmFindsNothing() {
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE))
                .thenReturn(List.of(new Place("1", "Dedeman", 44.41, 26.11)));

        assertEquals(List.of("place:1"), keys(search(HARDWARE)));
    }

    @Test
    void onlyOsmIsUsedWhenPlacesIsOffOrCapped() {
        givenOsmShops(HARDWARE, shopsAt(0.001, 1));
        when(placesUsageService.tryUse()).thenReturn(false);

        assertEquals(List.of("osm:node:0"), keys(search(HARDWARE)));

        verifyNoInteractions(googlePlacesClient);
    }

    @Test
    void onlyOsmIsUsedWhenPlacesUsageCannotBeCounted() {
        givenOsmShops(HARDWARE, shopsAt(0.001, 1));
        when(placesUsageService.tryUse()).thenThrow(new IllegalStateException("database unavailable"));

        assertEquals(List.of("osm:node:0"), keys(search(HARDWARE)));

        verifyNoInteractions(googlePlacesClient);
    }

    @Test
    void allTypesShareOneRequestAndEveryRequestIsCounted() {
        when(googlePlacesClient.findNearbyPlaces(List.of("liquor_store", "supermarket"), LATITUDE, LONGITUDE))
                .thenReturn(List.of(
                        new Place("1", "Kaufland", 44.4, 26.1),
                        new Place("2", "Mega Image", 44.41, 26.11),
                        new Place("3", "Mega Image", 44.43, 26.13)));
        when(googlePlacesClient.findNearbyPlacesByKeyword("bauturi", LATITUDE, LONGITUDE)).thenReturn(List.of(
                new Place("2", "Mega Image", 44.41, 26.11),
                new Place("4", "Penny", 44.42, 26.12)));

        assertEquals(List.of("place:1", "place:2", "place:3", "place:4"), keys(search(DRINKS)));

        verify(placesUsageService, times(2)).tryUse();
        verifyNoMoreInteractions(googlePlacesClient);
    }

    @Test
    void categoryWithoutPlacesTypesIsSearchedOnlyByKeyword() {
        search(new ShopTypes(true, List.of("shop=stationery"), List.of(), List.of("papetarie")));

        verify(googlePlacesClient).findNearbyPlacesByKeyword("papetarie", LATITUDE, LONGITUDE);
        verify(placesUsageService, times(1)).tryUse();
        verifyNoMoreInteractions(googlePlacesClient);
    }

    @Test
    void failedPlacesRequestKeepsTheOtherResults() {
        givenOsmShops(DRINKS, shopsAt(0.001, 1));
        when(googlePlacesClient.findNearbyPlaces(anyList(), anyDouble(), anyDouble()))
                .thenThrow(new RuntimeException("403 Forbidden"));
        when(googlePlacesClient.findNearbyPlacesByKeyword("bauturi", LATITUDE, LONGITUDE))
                .thenReturn(List.of(new Place("4", "Penny", 44.42, 26.12)));

        assertEquals(List.of("osm:node:0", "place:4"), keys(search(DRINKS)));
    }

    @Test
    void categoryThatIsNotSearchableCallsNoSource() {
        assertTrue(search(new ShopTypes(false, List.of(), List.of(), List.of())).isEmpty());

        verifyNoInteractions(googlePlacesClient, physicalStoreDiscoveryService);
    }

    @Test
    void nothingIsSearchedWithoutALocation() {
        assertTrue(webSearchService.findShopLocations(HARDWARE, null, null).isEmpty());

        verifyNoInteractions(googlePlacesClient, physicalStoreDiscoveryService);
    }

    @Test
    void shopFoundInBothSourcesKeepsItsOsmEntry() {
        givenOsmShops(HARDWARE, List.of(new PhysicalStoreCandidate(
                "osm:node:42", "SuperMercato", 44.4525, 26.0723, "hardware", "openstreetmap")));
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE)).thenReturn(List.of(
                new Place("1", "SuperMercato - Magazin Italian Banu Manta", 44.4525542, 26.0722544),
                new Place("2", "Alt magazin", 44.4525542, 26.0722544)));

        assertEquals(List.of("osm:node:42", "place:2"), keys(search(HARDWARE)));
    }

    @Test
    void aMapShopApprovedElsewhereDoesNotHideTheShopFromPlaces() {
        List<PhysicalStoreCandidate> onMap = new ArrayList<>(shopsAt(0.001, 2));
        onMap.add(new PhysicalStoreCandidate("osm:node:9", "Dedeman", 44.405, 26.1, "hardware", "openstreetmap"));
        ShopAreaCacheService cache = mock();
        when(cache.find(any(), anyString(), anyInt())).thenReturn(Optional.of(new CachedArea(true, onMap)));
        when(companyShopService.findApprovedPlaces(any())).thenReturn(Map.of(
                "osm:node:9", new DiscoveredShop("Firma", 44.6, 26.1, "osm:node:9")));
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE))
                .thenReturn(List.of(new Place("1", "Dedeman", 44.405, 26.1)));
        WebSearchServiceImp search = new WebSearchServiceImp(googlePlacesClient,
                new OpenStreetMapPhysicalStoreDiscoveryService(mock(), cache, companyShopService, true, 2_000, 40),
                placesUsageService, appSettingsService, placesStatisticsService, companyShopService);

        assertEquals(List.of("osm:node:0", "osm:node:1", "place:1"),
                keys(search.findShopLocations(HARDWARE, LATITUDE, LONGITUDE)));
    }

    @Test
    void shopsFromPlacesAreComparedAtTheirApprovedPlace() {
        givenOsmShops(HARDWARE, List.of(
                new PhysicalStoreCandidate("osm:node:1", "Dedeman", 44.405, 26.1, "hardware", "openstreetmap"),
                new PhysicalStoreCandidate("osm:node:2", "Hornbach", 44.41, 26.1, "hardware", "openstreetmap")));
        when(companyShopService.findApprovedPlaces(List.of("place:1", "place:2"))).thenReturn(Map.of(
                "place:1", new DiscoveredShop("Firma", 44.405, 26.1, "1"),
                "place:2", new DiscoveredShop("Firma", 44.395, 26.1, "2")));
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE)).thenReturn(List.of(
                new Place("1", "Dedeman", 44.398, 26.1), new Place("2", "Hornbach", 44.41, 26.1)));

        List<DiscoveredShop> result = search(HARDWARE);

        assertEquals(List.of("osm:node:1", "osm:node:2", "place:2"), keys(result));
        assertEquals(44.395, result.getLast().latitude());
    }

    @Test
    void shopsFromPlacesApprovedOutsideTheSearchAreaAreLeftOut() {
        when(companyShopService.findApprovedPlaces(any())).thenReturn(Map.of(
                "place:1", new DiscoveredShop("Firma", 44.4175, 26.1, "1"),
                "place:2", new DiscoveredShop("Firma", 44.6, 26.1, "2"),
                "place:4", new DiscoveredShop("Firma", 44.4153, 26.1214, "4"),
                "place:5", new DiscoveredShop("Firma", 44.424, 26.1214, "5")));
        when(googlePlacesClient.findNearbyPlaces(List.of("hardware_store"), LATITUDE, LONGITUDE)).thenReturn(List.of(
                new Place("1", "Mutat aproape", 44.401, 26.1), new Place("2", "Mutat departe", 44.401, 26.1),
                new Place("3", "Dedeman", 44.401, 26.1), new Place("4", "La marginea zonei", 44.4153, 26.1214),
                new Place("5", "Mutat de la margine", 44.4153, 26.1214)));

        List<DiscoveredShop> result = search(HARDWARE);

        assertEquals(List.of("place:1", "place:3", "place:4"), keys(result));
        assertEquals(44.4175, result.getFirst().latitude());
    }

    @Test
    void searchAnsweredByOsmIsCountedWithoutPlaces() {
        givenOsmShops(HARDWARE, shopsAt(0.001, 3));

        search(HARDWARE);

        assertEquals(PlacesSearchStatistics.osmOnly(), statistics(HARDWARE));
    }

    @Test
    void onlyShopsMissingFromOsmAndFromEarlierCallsAreCountedAsNew() {
        givenOsmShops(DRINKS, List.of(new PhysicalStoreCandidate(
                "osm:node:42", "SuperMercato", 44.4525, 26.0723, "alcohol", "openstreetmap")));
        when(googlePlacesClient.findNearbyPlaces(anyList(), anyDouble(), anyDouble())).thenReturn(List.of(
                new Place("1", "SuperMercato Banu Manta", 44.4525, 26.0723),
                new Place("2", "Kaufland", 44.41, 26.11),
                new Place("3", "Penny", 44.42, 26.12)));
        when(googlePlacesClient.findNearbyPlacesByKeyword("bauturi", LATITUDE, LONGITUDE)).thenReturn(List.of(
                new Place("3", "Penny", 44.42, 26.12),
                new Place("4", "Vinoteca", 44.43, 26.13)));

        search(DRINKS);

        PlacesSearchStatistics statistics = statistics(DRINKS);
        assertTrue(statistics.placesNeeded());
        assertEquals(1, statistics.typeCalls());
        assertEquals(1, statistics.keywordCalls());
        assertEquals(2, statistics.typeNewShops());
        assertEquals(1, statistics.keywordNewShops());
        assertEquals(0, statistics.blockedCalls());
        assertEquals(0, statistics.errors());
    }

    @Test
    void callsThatAreNotAllowedAreCountedAsBlocked() {
        when(placesUsageService.tryUse()).thenReturn(false);

        search(DRINKS);

        assertEquals(new PlacesSearchStatistics(true, 0, 0, 0, 0, 2, 0, 0), statistics(DRINKS));
    }

    @Test
    void failedCallIsCountedAsACallAndAnError() {
        when(googlePlacesClient.findNearbyPlaces(anyList(), anyDouble(), anyDouble()))
                .thenThrow(new RuntimeException("403 Forbidden"));

        search(DRINKS);

        PlacesSearchStatistics statistics = statistics(DRINKS);
        assertEquals(1, statistics.typeCalls());
        assertEquals(1, statistics.keywordCalls());
        assertEquals(1, statistics.errors());
    }

    private PlacesSearchStatistics statistics(ShopTypes shopTypes) {
        ArgumentCaptor<PlacesSearchStatistics> captor = ArgumentCaptor.forClass(PlacesSearchStatistics.class);
        verify(placesStatisticsService, times(1)).record(eq(shopTypes), captor.capture());
        return captor.getValue();
    }

    private List<DiscoveredShop> search(ShopTypes shopTypes) {
        return webSearchService.findShopLocations(shopTypes, LATITUDE, LONGITUDE);
    }

    private void givenOsmShops(ShopTypes shopTypes, List<PhysicalStoreCandidate> shops) {
        when(physicalStoreDiscoveryService.findNearby(shopTypes.osmTags(), LATITUDE, LONGITUDE)).thenReturn(shops);
    }

    private List<PhysicalStoreCandidate> shopsAt(double latitudeOffset, int count) {
        List<PhysicalStoreCandidate> shops = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            shops.add(new PhysicalStoreCandidate("osm:node:" + i, "Magazin " + i,
                    LATITUDE + latitudeOffset + i * 0.0001, LONGITUDE, "hardware", "openstreetmap"));
        }
        return shops;
    }

    private List<String> keys(List<DiscoveredShop> shops) {
        return shops.stream().map(DiscoveredShop::identityKey).toList();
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
