package com.buybeacon.backend.client;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GooglePlacesClientTest {

    private static final String NEARBY_URL = "https://places.googleapis.com/v1/places:searchNearby";
    private static final String TEXT_URL = "https://places.googleapis.com/v1/places:searchText";

    private static final String DETAILS_URL = "https://places.googleapis.com/v1/places/";

    private MockRestServiceServer server;

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final GooglePlacesClient client = new GooglePlacesClient(
            new RestTemplateBuilder().additionalCustomizers(
                    restTemplate -> server = MockRestServiceServer.bindTo(restTemplate).build()),
            "test-key",
            meterRegistry);

    @Test
    void allTypesAreSearchedInOneRequest() {
        server.expect(requestTo(NEARBY_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Goog-Api-Key", "test-key"))
                .andExpect(header("X-Goog-FieldMask", "places.id,places.displayName,places.location"))
                .andExpect(jsonPath("$.includedTypes", contains("supermarket", "grocery_store")))
                .andExpect(jsonPath("$.maxResultCount").value(20))
                .andExpect(jsonPath("$.rankPreference").value("DISTANCE"))
                .andExpect(jsonPath("$.locationRestriction.circle.center.latitude").value(44.456))
                .andExpect(jsonPath("$.locationRestriction.circle.center.longitude").value(26.073))
                .andExpect(jsonPath("$.locationRestriction.circle.radius").value(2000.0))
                .andRespond(withSuccess("""
                        {"places":[
                          {"id":"1","displayName":{"text":"Băcănia","languageCode":"ro"},
                           "location":{"latitude":44.4561,"longitude":26.0731}},
                          {"id":"2","displayName":{"text":"PENNY"},
                           "location":{"latitude":44.457,"longitude":26.074}}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        List<Place> places = client.findNearbyPlaces(List.of("supermarket", "grocery_store"), 44.456, 26.073);

        assertThat(places).containsExactly(
                new Place("1", "Băcănia", 44.4561, 26.0731),
                new Place("2", "PENNY", 44.457, 26.074));
        assertThat(requestCount("type", "success")).isEqualTo(1);
        server.verify();
    }

    @Test
    void citySearchRequestsAndFollowsPageTokens() {
        server.expect(requestTo(TEXT_URL))
                .andExpect(header("X-Goog-FieldMask", "places.id,places.displayName,places.location,nextPageToken"))
                .andExpect(jsonPath("$.pageToken").doesNotExist())
                .andRespond(withSuccess("{\"nextPageToken\":\"page2\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(TEXT_URL))
                .andExpect(jsonPath("$.pageToken").value("page2"))
                .andExpect(jsonPath("$.locationRestriction.rectangle.high.latitude").value(45.0))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        var first = client.searchCityPage("Lidl", 44, 25, 45, 26, null);
        assertThat(first.nextToken()).isEqualTo("page2");
        assertThat(client.searchCityPage("Lidl", 44, 25, 45, 26, first.nextToken()).nextToken()).isEmpty();
        server.verify();
    }

    @Test
    void keywordIsSearchedAsTextInTheSameArea() {
        server.expect(requestTo(TEXT_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.textQuery").value("corpuri de iluminat"))
                .andExpect(jsonPath("$.pageSize").value(20))
                .andExpect(jsonPath("$.rankPreference").value("DISTANCE"))
                .andExpect(jsonPath("$.locationRestriction.rectangle.low.latitude", closeTo(44.4380, 0.0001)))
                .andExpect(jsonPath("$.locationRestriction.rectangle.low.longitude", closeTo(26.0478, 0.0001)))
                .andExpect(jsonPath("$.locationRestriction.rectangle.high.latitude", closeTo(44.4740, 0.0001)))
                .andExpect(jsonPath("$.locationRestriction.rectangle.high.longitude", closeTo(26.0982, 0.0001)))
                .andRespond(withSuccess("""
                        {"places":[{"id":"3","displayName":{"text":"Lustre"},
                         "location":{"latitude":44.456,"longitude":26.073}}]}
                        """, MediaType.APPLICATION_JSON));

        List<Place> places = client.findNearbyPlacesByKeyword("corpuri de iluminat", 44.456, 26.073);

        assertThat(places).containsExactly(new Place("3", "Lustre", 44.456, 26.073));
        assertThat(requestCount("keyword", "success")).isEqualTo(1);
        server.verify();
    }

    @Test
    void emptyResponseMeansNoPlaces() {
        server.expect(requestTo(NEARBY_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(client.findNearbyPlaces(List.of("pet_store"), 44.456, 26.073)).isEmpty();
    }

    @Test
    void failedRequestIsRecordedAndRethrown() {
        server.expect(requestTo(NEARBY_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.findNearbyPlaces(List.of("pharmacy"), 44.456, 26.073))
                .isInstanceOf(HttpClientErrorException.class);

        assertThat(requestCount("type", "error")).isEqualTo(1);
        assertThat(meterRegistry.find(GooglePlacesClient.REQUESTS_METRIC).timers()).hasSize(1);
    }

    @Test
    void repeatedRequestsAccumulateOnTheSameTimer() {
        server.expect(requestTo(NEARBY_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(NEARBY_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.findNearbyPlaces(List.of("supermarket"), 44.456, 26.073);
        client.findNearbyPlaces(List.of("pharmacy"), 44.456, 26.073);

        assertThat(requestCount("type", "success")).isEqualTo(2);
    }

    @Test
    void readsOnlyTheNeededDetailsOfAPlace() {
        server.expect(requestTo(DETAILS_URL + "ChIJ-1_a"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Goog-Api-Key", "test-key"))
                .andExpect(header("X-Goog-FieldMask", "id,displayName,location"))
                .andRespond(withSuccess("""
                        {"id":"ChIJ-1_a","displayName":{"text":"Băcănia"},
                         "location":{"latitude":44.4561,"longitude":26.0731}}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.findPlace("ChIJ-1_a")).contains(new Place("ChIJ-1_a", "Băcănia", 44.4561, 26.0731));
        assertThat(requestCount("details", "success")).isEqualTo(1);
        server.verify();
    }

    @Test
    void aMissingPlaceHasNoDetails() {
        server.expect(requestTo(DETAILS_URL + "gone")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(DETAILS_URL + "wrong")).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(requestTo(DETAILS_URL + "empty"))
                .andRespond(withSuccess("{\"id\":\"empty\"}", MediaType.APPLICATION_JSON));

        assertThat(client.findPlace("gone")).isEmpty();
        assertThat(client.findPlace("wrong")).isEmpty();
        assertThat(client.findPlace("empty")).isEmpty();
    }

    private long requestCount(String query, String outcome) {
        Timer timer = meterRegistry.find(GooglePlacesClient.REQUESTS_METRIC)
                .tag("query", query)
                .tag("outcome", outcome)
                .timer();
        return timer == null ? 0 : timer.count();
    }
}
