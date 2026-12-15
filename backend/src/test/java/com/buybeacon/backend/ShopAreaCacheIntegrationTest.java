package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.service.CachedArea;
import com.buybeacon.backend.service.PhysicalStoreCandidate;
import com.buybeacon.backend.service.PhysicalStoreDiscoveryService;
import com.buybeacon.backend.service.ShopAreaCacheService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class ShopAreaCacheIntegrationTest {

    private static final MapCell CELL = MapCell.of(44.4560, 26.0730);
    private static final String FOOD = "shop=convenience,shop=supermarket";
    private static final String PETS = "shop=pet";
    private static final int RADIUS = 2_750;
    private static final PhysicalStoreCandidate MARKET = store("osm:node:1", "Băcănia");
    private static final PhysicalStoreCandidate KIOSK = store("osm:node:2", "Chioșc");

    @Autowired
    private ShopAreaCacheService cacheService;

    @Autowired
    private PhysicalStoreDiscoveryService discoveryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private OpenStreetMapOverpassClient overpassClient;

    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM shop_area_cache");
        setCacheDays("7");
    }

    @Test
    void unknownAreaIsNotFound() {
        assertThat(cacheService.find(CELL, FOOD, RADIUS)).isEmpty();
    }

    @Test
    void savedShopsAreReadBackOnlyForTheSameAreaAndTags() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET, KIOSK));

        CachedArea area = cacheService.find(CELL, FOOD, RADIUS).orElseThrow();

        assertThat(area.fresh()).isTrue();
        assertThat(area.stores()).containsExactlyInAnyOrder(MARKET, KIOSK);
        assertThat(cacheService.find(CELL, PETS, RADIUS)).isEmpty();
        assertThat(cacheService.find(new MapCell(CELL.x() + 1, CELL.y()), FOOD, RADIUS)).isEmpty();
    }

    @Test
    void areaWithoutShopsIsAlsoSaved() {
        cacheService.save(CELL, FOOD, RADIUS, List.of());

        assertThat(cacheService.find(CELL, FOOD, RADIUS)).contains(new CachedArea(true, List.of()));
    }

    @Test
    void savingAgainReplacesTheShops() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET, KIOSK));
        cacheService.save(CELL, FOOD, RADIUS, List.of(KIOSK));

        assertThat(cacheService.find(CELL, FOOD, RADIUS)).contains(new CachedArea(true, List.of(KIOSK)));
        assertThat(count("shop_area_cache")).isEqualTo(1);
        assertThat(count("cached_shops")).isEqualTo(1);
    }

    @Test
    void shopsExpireAfterTheConfiguredNumberOfDays() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));
        setAge(6);
        assertThat(cacheService.find(CELL, FOOD, RADIUS)).contains(new CachedArea(true, List.of(MARKET)));

        setCacheDays("5");

        assertThat(cacheService.find(CELL, FOOD, RADIUS)).contains(new CachedArea(false, List.of(MARKET)));
    }

    @Test
    void invalidSettingFallsBackToSevenDays() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));
        setCacheDays("abc");
        setAge(6);
        assertThat(cacheService.find(CELL, FOOD, RADIUS).orElseThrow().fresh()).isTrue();

        setAge(8);

        assertThat(cacheService.find(CELL, FOOD, RADIUS).orElseThrow().fresh()).isFalse();
    }

    @Test
    void areaSavedWithAnotherRadiusIsNotFresh() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));

        assertThat(cacheService.find(CELL, FOOD, RADIUS + 1).orElseThrow().fresh()).isFalse();
    }

    @Test
    void areasOlderThanThirtyDaysAreDeletedOnSave() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));
        setAge(31);

        cacheService.save(CELL, PETS, RADIUS, List.of(KIOSK));

        assertThat(cacheService.find(CELL, FOOD, RADIUS)).isEmpty();
        assertThat(cacheService.find(CELL, PETS, RADIUS)).isPresent();
        assertThat(count("cached_shops")).isEqualTo(1);
    }

    @Test
    void veryOldAreaCanBeSavedAgain() {
        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));
        setAge(31);

        cacheService.save(CELL, FOOD, RADIUS, List.of(MARKET));

        assertThat(cacheService.find(CELL, FOOD, RADIUS)).contains(new CachedArea(true, List.of(MARKET)));
    }

    @Test
    void secondSearchInTheSameAreaDoesNotCallOverpass() {
        JsonNode response = new ObjectMapper().readTree("""
                {"elements":[{"type":"node","id":1,"lat":44.4560,"lon":26.0730,
                 "tags":{"shop":"supermarket","name":"Băcănia"}}]}
                """);
        when(overpassClient.execute(anyString())).thenReturn(response);
        List<String> tags = List.of("shop=supermarket", "shop=convenience");

        List<PhysicalStoreCandidate> first = discoveryService.findNearby(tags, 44.4560, 26.0730);
        List<PhysicalStoreCandidate> second = discoveryService.findNearby(tags, 44.4561, 26.0731);

        assertThat(first).containsExactly(MARKET);
        assertThat(second).isEqualTo(first);
        verify(overpassClient, times(1)).execute(anyString());
    }

    private static PhysicalStoreCandidate store(String sourceId, String name) {
        return new PhysicalStoreCandidate(sourceId, name, 44.4560, 26.0730, "supermarket", "openstreetmap");
    }

    private void setCacheDays(String days) {
        jdbcTemplate.update("UPDATE app_settings SET setting_value = ? WHERE setting_key = 'osm.cache-days'", days);
    }

    private void setAge(int days) {
        jdbcTemplate.update("UPDATE shop_area_cache SET fetched_at = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(days))));
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
