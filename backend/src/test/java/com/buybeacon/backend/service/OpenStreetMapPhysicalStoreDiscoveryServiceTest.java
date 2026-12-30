package com.buybeacon.backend.service;

import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.model.MapCell;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenStreetMapPhysicalStoreDiscoveryServiceTest {

    private static final List<String> HARDWARE_TAGS = List.of("shop=hardware", "shop=doityourself");
    private static final List<String> FOOD_TAGS = List.of("shop=supermarket", "shop=convenience");
    private static final List<String> PHARMACY_TAGS = List.of("amenity=pharmacy");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private OpenStreetMapOverpassClient overpassClient;

    @Mock
    private CompanyShopService companyShopService;

    private final FakeShopAreaCache cache = new FakeShopAreaCache();

    private OpenStreetMapPhysicalStoreDiscoveryService service;

    @BeforeEach
    void setUp() {
        service = new OpenStreetMapPhysicalStoreDiscoveryService(
                overpassClient, cache, companyShopService, true, 2_000, 10);
    }

    @Test
    void findsOnlyCustomerFacingPhysicalHardwareStores_andSortsByDistance() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("""
                {"elements":[
                  {"type":"node","id":1,"lat":44.4100,"lon":26.1100,
                   "tags":{"shop":"hardware","name":"Feroneria departe"}},
                  {"type":"way","id":2,"center":{"lat":44.4010,"lon":26.1010},
                   "tags":{"shop":"doityourself","name":"Brico aproape"}},
                  {"type":"node","id":3,"lat":44.4020,"lon":26.1020,
                   "tags":{"shop":"hardware","name":"Depozit","warehouse":"yes"}},
                  {"type":"node","id":4,"lat":44.4030,"lon":26.1030,
                   "tags":{"shop":"hardware","name":"Magazin privat","access":"private"}},
                  {"type":"node","id":5,"lat":44.4040,"lon":26.1040,
                   "tags":{"shop":"hardware","name":"Fost magazin","disused":"yes"}},
                  {"type":"node","id":6,"lat":44.4050,"lon":26.1050,
                   "tags":{"office":"company","name":"Sediu"}}
                ]}
                """));

        List<PhysicalStoreCandidate> result = service.findNearby(HARDWARE_TAGS, 44.4, 26.1);

        assertEquals(2, result.size());
        assertEquals("Brico aproape", result.get(0).name());
        assertEquals("osm:way:2", result.get(0).sourceId());
        assertEquals("Feroneria departe", result.get(1).name());
        assertTrue(result.stream().allMatch(shop -> shop.source().equals("openstreetmap")));
    }

    @Test
    void includesAmenityPharmacies_andGivesUnnamedStoresAHonestLabel() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("""
                {"elements":[
                  {"type":"node","id":7,"lat":44.4,"lon":26.1,
                   "tags":{"amenity":"pharmacy"}}
                ]}
                """));

        List<PhysicalStoreCandidate> result = service.findNearby(PHARMACY_TAGS, 44.4, 26.1);

        assertEquals(1, result.size());
        assertEquals("Farmacie", result.get(0).name());
        assertEquals("pharmacy", result.get(0).storeType());
    }

    @Test
    void onlyTheUnlimitedSearchReturnsMoreShopsThanTheLimit() throws Exception {
        StringBuilder elements = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            elements.append(i == 0 ? "" : ",").append(
                    "{\"type\":\"node\",\"id\":%d,\"lat\":44.4%02d,\"lon\":26.1,\"tags\":{\"shop\":\"supermarket\"}}"
                            .formatted(i, i));
        }
        when(overpassClient.execute(anyString()))
                .thenReturn(objectMapper.readTree("{\"elements\":[" + elements + "]}"));

        assertEquals(10, service.findNearby(FOOD_TAGS, 44.4, 26.1).size());
        assertEquals(12, service.findAllNearby(FOOD_TAGS, 44.4, 26.1).size());
    }

    @Test
    void approvedPlacesDecideWhichShopsAreClosest() {
        StringBuilder elements = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            elements.append(i == 0 ? "" : ",").append(
                    "{\"type\":\"node\",\"id\":%d,\"lat\":44.4%02d,\"lon\":26.1,\"tags\":{\"shop\":\"supermarket\",\"name\":\"%d\"}}"
                            .formatted(i, i, i));
        }
        when(overpassClient.execute(anyString()))
                .thenReturn(objectMapper.readTree("{\"elements\":[" + elements + "]}"));
        when(companyShopService.findApprovedPlaces(argThat(ids -> ids.contains("osm:node:0")))).thenReturn(Map.of(
                "osm:node:0", new DiscoveredShop("Firma", 44.6, 26.1, "osm:node:0"),
                "osm:node:11", new DiscoveredShop("Firma", 44.4, 26.1, "osm:node:11")));

        List<PhysicalStoreCandidate> closest = service.findNearby(FOOD_TAGS, 44.4, 26.1);

        assertEquals(List.of("11", "1", "2", "3", "4", "5", "6", "7", "8", "9"), names(closest));
        assertEquals(44.4, closest.getFirst().latitude());
        assertEquals(11, service.findAllNearby(FOOD_TAGS, 44.4, 26.1).size());
        assertTrue(cache.areas.values().stream().flatMap(List::stream)
                .anyMatch(store -> store.name().equals("0") && store.latitude() == 44.4));
    }

    @Test
    void pharmacyTagDoesNotMatchDrugstores() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("""
                {"elements":[
                  {"type":"node","id":8,"lat":44.4,"lon":26.1,
                   "tags":{"shop":"chemist","name":"Drogherie"}}
                ]}
                """));

        assertTrue(service.findNearby(PHARMACY_TAGS, 44.4, 26.1).isEmpty());
    }

    @Test
    void pharmacyIsNotReturnedForOtherTags() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("""
                {"elements":[
                  {"type":"node","id":9,"lat":44.4,"lon":26.1,
                   "tags":{"amenity":"pharmacy","name":"Farmacie"}}
                ]}
                """));

        assertTrue(service.findNearby(FOOD_TAGS, 44.4, 26.1).isEmpty());
    }

    @Test
    void groupsTagsByKeyInTheQuery() {
        String query = service.buildQuery(
                List.of("shop=medical_supply", "amenity=pharmacy", "shop=chemist"), 44.4, 26.1);

        assertEquals("[out:json][timeout:10];("
                + "nwr(around:2750,44.4,26.1)[\"amenity\"~\"^(pharmacy)$\"];"
                + "nwr(around:2750,44.4,26.1)[\"shop\"~\"^(chemist|medical_supply)$\"];"
                + ");out center tags;", query);
    }

    @Test
    void buildsABoundedCategoryQuery() {
        String query = service.buildQuery(HARDWARE_TAGS, 44.4, 26.1);

        assertTrue(query.contains("[timeout:10]"));
        assertTrue(query.contains("around:2750,44.4,26.1"));
        assertTrue(query.contains("doityourself|hardware"));
        assertFalse(query.contains("amenity"));
        assertTrue(query.endsWith("out center tags;"));
    }

    @Test
    void reusesSavedShopsForSameAreaAndCategory() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("{\"elements\":[]}"));

        service.findNearby(FOOD_TAGS, 44.40001, 26.10001);
        service.findNearby(FOOD_TAGS, 44.40002, 26.10002);

        verify(overpassClient, times(1)).execute(anyString());
    }

    @Test
    void cacheIsSeparateForEachSetOfTags() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("{\"elements\":[]}"));

        service.findNearby(FOOD_TAGS, 44.4, 26.1);
        service.findNearby(HARDWARE_TAGS, 44.4, 26.1);

        verify(overpassClient, times(2)).execute(anyString());
    }

    @Test
    void doesNotCallOverpassWithoutTags() {
        assertTrue(service.findNearby(List.of(), 44.4, 26.1).isEmpty());

        verify(overpassClient, never()).execute(anyString());
    }

    @Test
    void returnsEmptyWhenOverpassIsUnavailable() {
        when(overpassClient.execute(anyString())).thenThrow(new RuntimeException("timeout"));

        assertTrue(service.findNearby(FOOD_TAGS, 44.4, 26.1).isEmpty());
    }

    @Test
    void orderOfTagsDoesNotMatter() throws Exception {
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("{\"elements\":[]}"));

        service.findNearby(List.of("shop=supermarket", "shop=convenience"), 44.4, 26.1);
        service.findNearby(List.of("shop=convenience", "shop=supermarket"), 44.4, 26.1);

        verify(overpassClient, times(1)).execute(anyString());
    }

    @Test
    void savesTheWholeAreaButReturnsOnlyShopsWithinTheRadius() throws Exception {
        MapCell cell = MapCell.of(44.4, 26.1);
        double latitude = cell.centerLatitude();
        double longitude = cell.centerLongitude();
        when(overpassClient.execute(anyString())).thenReturn(objectMapper.readTree("""
                {"elements":[
                  {"type":"node","id":1,"lat":%s,"lon":%s,"tags":{"shop":"supermarket","name":"Centru"}},
                  {"type":"node","id":2,"lat":%s,"lon":%s,"tags":{"shop":"supermarket","name":"Nord"}}
                ]}
                """.formatted(latitude, longitude, latitude + 0.0207, longitude)));

        assertEquals(List.of("Centru"), names(service.findNearby(FOOD_TAGS, latitude, longitude)));
        assertEquals(List.of("Centru", "Nord"), names(service.findNearby(FOOD_TAGS, latitude + 0.004, longitude)));
        verify(overpassClient, times(1)).execute(anyString());
    }

    @Test
    void expiredShopsAreFetchedAgain() {
        JsonNode before = supermarket("Vechi");
        JsonNode after = supermarket("Nou");
        when(overpassClient.execute(anyString())).thenReturn(before, after);

        service.findNearby(FOOD_TAGS, 44.4, 26.1);
        cache.fresh = false;

        assertEquals(List.of("Nou"), names(service.findNearby(FOOD_TAGS, 44.4, 26.1)));
    }

    @Test
    void expiredShopsAreUsedWhenOverpassIsUnavailable() {
        JsonNode before = supermarket("Vechi");
        when(overpassClient.execute(anyString())).thenReturn(before).thenThrow(new RuntimeException("timeout"));

        service.findNearby(FOOD_TAGS, 44.4, 26.1);
        cache.fresh = false;

        assertEquals(List.of("Vechi"), names(service.findNearby(FOOD_TAGS, 44.4, 26.1)));
    }

    @Test
    void failedSearchIsNotSaved() {
        JsonNode noElements = objectMapper.readTree("{}");
        JsonNode timedOut = objectMapper.readTree(
                "{\"elements\":[],\"remark\":\"runtime error: Query timed out\"}");
        JsonNode found = supermarket("Gasit");
        when(overpassClient.execute(anyString()))
                .thenThrow(new RuntimeException("timeout"))
                .thenReturn(noElements, timedOut, found);

        assertTrue(service.findNearby(FOOD_TAGS, 44.4, 26.1).isEmpty());
        assertTrue(service.findNearby(FOOD_TAGS, 44.4, 26.1).isEmpty());
        assertTrue(service.findNearby(FOOD_TAGS, 44.4, 26.1).isEmpty());
        assertEquals(List.of("Gasit"), names(service.findNearby(FOOD_TAGS, 44.4, 26.1)));
    }

    @Test
    void searchWorksWhenTheCacheIsUnavailable() {
        JsonNode found = supermarket("Gasit");
        when(overpassClient.execute(anyString())).thenReturn(found);
        cache.broken = true;

        assertEquals(List.of("Gasit"), names(service.findNearby(FOOD_TAGS, 44.4, 26.1)));
    }

    @Test
    void simultaneousSearchesShareOneRequest() {
        JsonNode found = supermarket("Gasit");
        when(overpassClient.execute(anyString())).thenAnswer(invocation -> {
            Thread.sleep(200);
            return found;
        });

        try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
            List<CompletableFuture<List<PhysicalStoreCandidate>>> searches = Stream.of(1, 2, 3)
                    .map(i -> CompletableFuture.supplyAsync(
                            () -> service.findNearby(FOOD_TAGS, 44.4, 26.1), executor))
                    .toList();
            searches.forEach(search -> assertEquals(List.of("Gasit"), names(search.join())));
        }

        verify(overpassClient, times(1)).execute(anyString());
    }

    private JsonNode supermarket(String name) {
        return objectMapper.readTree("""
                {"elements":[{"type":"node","id":1,"lat":44.4,"lon":26.1,
                 "tags":{"shop":"supermarket","name":"%s"}}]}
                """.formatted(name));
    }

    private List<String> names(List<PhysicalStoreCandidate> stores) {
        return stores.stream().map(PhysicalStoreCandidate::name).toList();
    }

    private static class FakeShopAreaCache implements ShopAreaCacheService {
        private final Map<String, List<PhysicalStoreCandidate>> areas = new HashMap<>();
        private boolean fresh = true;
        private boolean broken;

        @Override
        public Optional<PhysicalStoreCandidate> findShop(String sourceId) {
            return Optional.empty();
        }

        @Override
        public synchronized Optional<CachedArea> find(MapCell cell, String osmTags, int radiusMeters) {
            failIfBroken();
            return Optional.ofNullable(areas.get(cell + osmTags)).map(stores -> new CachedArea(fresh, stores));
        }

        @Override
        public synchronized void save(
                MapCell cell, String osmTags, int radiusMeters, List<PhysicalStoreCandidate> stores) {
            failIfBroken();
            areas.put(cell + osmTags, stores);
        }

        private void failIfBroken() {
            if (broken) {
                throw new IllegalStateException("database unavailable");
            }
        }
    }
}
