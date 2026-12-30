package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.dto.ShopNameRequest;
import com.buybeacon.backend.exception.ApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.*;

class ShopNameSearchTest {
    private final OpenStreetMapOverpassClient osm = mock();
    private final GooglePlacesClient google = mock();
    private final PlacesUsageService usage = mock();
    private final ShopAreaCacheService cache = mock();
    private final CompanyShopService companyShops = mock();
    private final ObjectMapper json = new ObjectMapper();
    private final ShopNameSearch search = new ShopNameSearch(osm,
            cache, google, usage, companyShops, true);
    private final ShopNameRequest request = new ShopNameRequest("Mircea", null, 44., 26., null, null, null, null);

    @Test
    void oneOsmMatchIsEnoughAndCanBeSelected() {
        when(osm.execute(anyString())).thenReturn(json.readTree("""
                {"elements":[{"type":"node","id":9,"lat":44.01,"lon":26,
                "tags":{"name":"Mircea","shop":"butcher"}}]}
                """));
        assertThat(search.find(request).shops()).singleElement().satisfies(s -> assertThat(s.shopId()).isEqualTo("osm:node:9"));
        verify(cache).save(any(), anyString(), eq(10000), argThat(stores -> stores.size() == 1));
        verifyNoInteractions(google, usage);
    }

    @Test
    void approvedStoresAreShownAtTheirApprovedPlace() {
        var stores = List.of(
                new PhysicalStoreCandidate("osm:node:1", "Mircea 1", 44.01, 26.01, "butcher", "openstreetmap"),
                new PhysicalStoreCandidate("osm:node:2", "Mircea 2", 44.02, 26.01, "butcher", "openstreetmap"),
                new PhysicalStoreCandidate("osm:node:3", "Mircea 3", 44.01, 26.01, "butcher", "openstreetmap"));
        when(cache.find(any(), anyString(), anyInt())).thenReturn(java.util.Optional.of(new CachedArea(true, stores)));
        when(companyShops.findApprovedPlaces(any())).thenReturn(java.util.Map.of(
                "osm:node:1", new DiscoveredShop("Firma", 44.03, 26.01, "osm:node:1"),
                "osm:node:3", new DiscoveredShop("Firma", 44.5, 26.01, "osm:node:3")));

        assertThat(search.find(request).shops()).extracting("storeName", "latitude")
                .containsExactly(tuple("Mircea 2", 44.02), tuple("Mircea 1", 44.03));
        verifyNoInteractions(osm, usage, google);
    }

    @Test
    void cachedResultsAreFilteredToTheViewportBeforeDecidingOnGoogle() {
        var inside = new PhysicalStoreCandidate("osm:node:1", "Mircea", 44.01, 26.01, "butcher", "openstreetmap");
        var outside = new PhysicalStoreCandidate("osm:node:2", "Mircea", 44.03, 26.01, "butcher", "openstreetmap");
        when(cache.find(any(), anyString(), anyInt())).thenReturn(
                java.util.Optional.of(new CachedArea(true, List.of(inside, outside))));
        var result = search.find(new ShopNameRequest("Mircea", null, null, null, 44., 26., 44.025, 26.1));
        assertThat(result.shops()).extracting("shopId").containsExactly("osm:node:1");
        verifyNoInteractions(osm, usage, google);
    }

    @Test
    void shopsAreSearchedAtTheirApprovedPlace() {
        var wrongOnMap = new PhysicalStoreCandidate("osm:node:1", "Mircea", 44.03, 26.01, "butcher", "openstreetmap");
        when(cache.find(any(), anyString(), anyInt())).thenReturn(
                java.util.Optional.of(new CachedArea(true, List.of(wrongOnMap))));
        when(companyShops.findApprovedPlaces(any())).thenReturn(java.util.Map.of(
                "osm:node:1", new DiscoveredShop("Firma", 44.01, 26.01, "osm:node:1")));

        var result = search.find(new ShopNameRequest("Mircea", null, null, null, 44., 26., 44.025, 26.1));

        assertThat(result.shops()).extracting("shopId", "latitude").containsExactly(tuple("osm:node:1", 44.01));
        verifyNoInteractions(osm, usage, google);
    }

    @Test
    void googleIsAskedWhenTheApprovedPlacesAreOutsideTheArea() {
        var wrongOnMap = new PhysicalStoreCandidate("osm:node:1", "Mircea", 44.01, 26.01, "butcher", "openstreetmap");
        when(cache.find(any(), anyString(), anyInt())).thenReturn(
                java.util.Optional.of(new CachedArea(true, List.of(wrongOnMap))));
        when(companyShops.findApprovedPlaces(List.of("osm:node:1"))).thenReturn(java.util.Map.of(
                "osm:node:1", new DiscoveredShop("Firma", 44.5, 26.01, "osm:node:1")));
        when(companyShops.findApprovedPlaces(List.of("place:a", "place:b"))).thenReturn(java.util.Map.of(
                "place:b", new DiscoveredShop("Firma", 44.5, 26.01, "b")));
        when(usage.tryUse()).thenReturn(true);
        when(google.searchByName(eq("Mircea"), anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(new Place("a", "Mircea", 44.02, 26), new Place("b", "Mircea", 44, 26)));

        assertThat(search.find(request).shops()).extracting("shopId").containsExactly("place:a");
    }

    @Test
    void excludesCornersAndPreservesBranches() {
        when(osm.execute(anyString())).thenReturn(json.readTree("""
                {"elements":[{"type":"node","id":9,"lat":44.08,"lon":26.1,
                "tags":{"name":"Mircea","shop":"butcher"}}]}
                """));
        when(usage.tryUse()).thenReturn(true);
        when(google.searchByName(eq("Mircea"), anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(new Place("a","Mircea",44.02,26), new Place("b","Mircea",44,26),
                        new Place("c","Mircea",44.08,26.1)));
        assertThat(search.find(request).shops()).extracting("shopId").containsExactly("place:b","place:a");
        verify(usage).tryUse();
    }

    private static final String CITY = """
            {"elements":[{"type":"relation","id":123,"members":[
              {"type":"way","role":"outer","geometry":[{"lat":44.8,"lon":24.8},{"lat":45.2,"lon":24.8},
                {"lat":45.2,"lon":25.2}]},
              {"type":"way","role":"outer","geometry":[{"lat":44.8,"lon":24.8},{"lat":44.8,"lon":25.2},
                {"lat":45.2,"lon":25.2}]},
              {"type":"way","role":"inner","geometry":[{"lat":45.01,"lon":25.01},{"lat":45.04,"lon":25.01},
                {"lat":45.04,"lon":25.04},{"lat":45.01,"lon":25.04},{"lat":45.01,"lon":25.01}]}
            ]}]}
            """;
    private final ShopNameRequest city = new ShopNameRequest("macelaria","Brasov",null,null,null,null,null,null);

    @Test
    void includesDistantBranchesAndNearbyEnclaves() {
        when(osm.execute(anyString())).thenReturn(json.readTree(CITY), json.readTree("""
                {"elements":[{"type":"way","id":8,"center":{"lat":45.15,"lon":25},
                "tags":{"name":"Măcelăria Mircea","shop":"butcher"}},
                {"type":"node","id":9,"lat":45.02,"lon":25.02,"tags":{"name":"Other","shop":"butcher"}}]}
                """));
        var result = search.find(city);
        assertThat(result.latitude()).isEqualTo(45);
        assertThat(result.radiusMeters()).isBetween(27000, 28000);
        assertThat(result.shops()).extracting("storeName").containsExactly("Other", "Măcelăria Mircea");
        verify(osm).execute(contains("m[aăâĂÂ]cel[aăâĂÂ]r[iîÎ][aăâĂÂ]"));
        verifyNoInteractions(usage, google);
    }

    @Test
    void checksEveryGooglePageAgainstTheCityRadiusAndCountsEachPage() {
        when(osm.execute(anyString())).thenReturn(json.readTree(CITY), json.readTree("{\"elements\":[]}"));
        when(usage.tryUse()).thenReturn(true);
        var first = new Place("a", "Mircea", 45.15, 25);
        var second = new Place("b", "Mircea", 45.16, 25);
        var outside = new Place("c", "Mircea", 45.23, 25.25);
        when(google.searchCityPage(anyString(), anyDouble(), anyDouble(), anyDouble(), anyDouble(), nullable(String.class)))
                .thenReturn(new GooglePlacesClient.SearchPage(List.of(first, outside), "next"),
                        new GooglePlacesClient.SearchPage(List.of(first, second), ""));
        assertThat(search.find(city).shops()).extracting("shopId").containsExactly("place:a", "place:b");
        verify(usage, times(2)).tryUse();
    }

    @Test
    void adminCentreDeterminesRadiusAndIncludesNeighbouringShopsBeyondTheCityBox() {
        var offset = CITY.replace("\"members\":[", "\"members\":[{\"type\":\"node\",\"role\":\"admin_centre\",\"lat\":45.1,\"lon\":25},");
        when(osm.execute(anyString())).thenReturn(json.readTree(offset), json.readTree("""
                {"elements":[{"type":"node","id":9,"lat":45.3,"lon":25,
                "tags":{"name":"Mircea","shop":"butcher"}}]}
                """));
        var result = search.find(city);
        assertThat(result.latitude()).isEqualTo(45.1);
        assertThat(result.radiusMeters()).isBetween(36000, 38000);
        assertThat(result.shops()).hasSize(1);
        verifyNoInteractions(usage, google);
    }

    @Test
    void missingOrBrokenBoundariesNeverFallBackToARadius() {
        when(osm.execute(anyString())).thenReturn(json.readTree("{\"elements\":[]}"),
                json.readTree("{\"elements\":[{\"members\":[]}]}"));
        assertThatThrownBy(() -> search.find(city)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> search.find(city)).isInstanceOf(ApiException.class);
        verifyNoInteractions(usage, google, cache);
    }

    @Test
    void cityAndMapRespectQuota() {
        var empty = json.readTree("{\"elements\":[]}");
        when(osm.execute(anyString())).thenReturn(json.readTree(CITY), empty);
        assertThatThrownBy(() -> search.find(new ShopNameRequest("Lidl","Brasov",null,null,null,null,null,null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> search.find(new ShopNameRequest("Lidl",null,null,null,44.,26.,44.1,26.1)))
                .isInstanceOf(ApiException.class);
        verify(usage, times(2)).tryUse();
        verifyNoInteractions(google);
    }

    @Test
    void incompleteResultsAndUnboundedQueriesNeverSpendQuota() {
        when(osm.execute(anyString())).thenReturn(json.readTree("{\"elements\":[],\"remark\":\"timeout\"}"));
        assertThatThrownBy(() -> search.find(request)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> search.find(new ShopNameRequest("Lidl",null,null,null,0.,0.,80.,90.)))
                .isInstanceOf(ApiException.class);
        verify(osm).execute(anyString());
        verifyNoInteractions(google, usage);
    }
}
