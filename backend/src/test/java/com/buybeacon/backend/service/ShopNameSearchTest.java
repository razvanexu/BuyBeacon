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
import static org.mockito.Mockito.*;

class ShopNameSearchTest {
    private final OpenStreetMapOverpassClient osm = mock();
    private final GooglePlacesClient google = mock();
    private final PlacesUsageService usage = mock();
    private final ShopAreaCacheService cache = mock();
    private final ObjectMapper json = new ObjectMapper();
    private final ShopNameSearch search = new ShopNameSearch(osm,
            cache, google, usage, true);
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

    @Test
    void citySearchUsesTheResolvedCenterAndRetainsAccentedNames() {
        when(osm.execute(anyString())).thenReturn(json.readTree("""
                {"elements":[{"lat":45,"lon":25}]}
                """), json.readTree("""
                {"elements":[{"type":"way","id":8,"center":{"lat":45,"lon":25},
                "tags":{"name":"Măcelăria Mircea","shop":"butcher"}}]}
                """));
        var result = search.find(new ShopNameRequest("macelaria","Brasov",null,null,null,null,null,null));
        assertThat(result.latitude()).isEqualTo(45);
        assertThat(result.shops()).extracting("storeName").containsExactly("Măcelăria Mircea");
        verify(osm).execute(contains("m[aăâĂÂ]cel[aăâĂÂ]r[iîÎ][aăâĂÂ]"));
        verifyNoInteractions(usage, google);
    }

    @Test
    void cityAndMapRespectQuota() {
        var empty = json.readTree("{\"elements\":[]}");
        when(osm.execute(anyString())).thenReturn(json.readTree("{\"elements\":[{\"lat\":45,\"lon\":25}]}"), empty);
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
