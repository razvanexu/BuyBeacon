package com.buybeacon.backend.client;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class GooglePlacesClient {

    static final String REQUESTS_METRIC = "places.api.requests";

    private static final Logger logger = LoggerFactory.getLogger(GooglePlacesClient.class);
    private static final String NEARBY_SEARCH_URL = "https://places.googleapis.com/v1/places:searchNearby";
    private static final String TEXT_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText";
    private static final String DETAILS_URL = "https://places.googleapis.com/v1/places/{id}";
    private static final String FIELD_MASK_HEADER = "X-Goog-FieldMask";
    private static final String FIELDS = "places.id,places.displayName,places.location";
    private static final String DETAILS_FIELDS = "id,displayName,location";
    private static final int MAX_RESULTS = 20;
    private static final double RADIUS_METERS = 2_000;
    private static final double METERS_PER_DEGREE = Math.toRadians(1) * 6_371_000;

    private final RestTemplate restTemplate;
    private final MeterRegistry meterRegistry;

    @Autowired
    public GooglePlacesClient(RestTemplateBuilder restTemplateBuilder,
                              @Value("${google.maps.api.key}") String apiKey,
                              MeterRegistry meterRegistry) {
        this.restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(10))
                .readTimeout(Duration.ofSeconds(10))
                .defaultHeader("X-Goog-Api-Key", apiKey)
                .defaultHeader(FIELD_MASK_HEADER, FIELDS)
                .build();
        this.meterRegistry = meterRegistry;
    }

    public List<Place> findNearbyPlaces(List<String> types, double latitude, double longitude) {
        logger.info("Searching nearby places with types {}", types);
        return search("type", NEARBY_SEARCH_URL, Map.of(
                "includedTypes", types,
                "maxResultCount", MAX_RESULTS,
                "rankPreference", "DISTANCE",
                "locationRestriction", Map.of("circle", Map.of(
                        "center", point(latitude, longitude),
                        "radius", RADIUS_METERS))));
    }

    public List<Place> findNearbyPlacesByKeyword(String keyword, double latitude, double longitude) {
        logger.info("Searching nearby places with keyword {}", keyword);
        double latitudeSpan = RADIUS_METERS / METERS_PER_DEGREE;
        double longitudeSpan = latitudeSpan / Math.cos(Math.toRadians(latitude));
        return search("keyword", TEXT_SEARCH_URL, Map.of(
                "textQuery", keyword,
                "pageSize", MAX_RESULTS,
                "rankPreference", "DISTANCE",
                "locationRestriction", Map.of("rectangle", Map.of(
                        "low", point(latitude - latitudeSpan, longitude - longitudeSpan),
                        "high", point(latitude + latitudeSpan, longitude + longitudeSpan)))));
    }

    public List<Place> searchByName(String name, double south, double west, double north, double east) {
        return search("shop-name", TEXT_SEARCH_URL, Map.of(
                "textQuery", name, "pageSize", MAX_RESULTS,
                "locationRestriction", Map.of("rectangle", Map.of(
                        "low", point(south, west), "high", point(north, east)))));
    }

    public record SearchPage(List<Place> places, String nextToken) {}

    public SearchPage searchCityPage(String name, double south, double west, double north, double east,
                                     String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("textQuery", name);
        body.put("pageSize", MAX_RESULTS);
        body.put("locationRestriction", Map.of("rectangle", Map.of(
                "low", point(south, west), "high", point(north, east))));
        if (token != null) body.put("pageToken", token);
        HttpHeaders headers = new HttpHeaders();
        headers.set(FIELD_MASK_HEADER, FIELDS + ",nextPageToken");
        JsonNode response = record("shop-name", () -> restTemplate.postForObject(
                TEXT_SEARCH_URL, new HttpEntity<>(body, headers), JsonNode.class));
        if (response == null) throw new IllegalStateException("Missing Places response");
        return new SearchPage(toPlaces(response), response.path("nextPageToken").asString(""));
    }

    public Optional<Place> findPlace(String placeId) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(FIELD_MASK_HEADER, DETAILS_FIELDS);
        try {
            JsonNode place = record("details", () -> restTemplate.exchange(
                    DETAILS_URL, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class, placeId).getBody());
            return Optional.ofNullable(place)
                    .filter(found -> found.hasNonNull("displayName") && found.hasNonNull("location"))
                    .map(this::toPlace);
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.BadRequest e) {
            return Optional.empty();
        }
    }

    private List<Place> search(String query, String url, Map<String, Object> request) {
        return toPlaces(record(query, () -> restTemplate.postForObject(url, request, JsonNode.class)));
    }

    private JsonNode record(String query, Supplier<JsonNode> request) {
        long start = System.nanoTime();
        String outcome = "error";
        try {
            JsonNode response = request.get();
            outcome = "success";
            return response;
        } finally {
            Timer.builder(REQUESTS_METRIC)
                    .tag("query", query)
                    .tag("outcome", outcome)
                    .register(meterRegistry)
                    .record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
        }
    }

    private List<Place> toPlaces(JsonNode response) {
        List<Place> places = new ArrayList<>();
        if (response == null) {
            return places;
        }
        for (JsonNode place : response.path("places")) {
            places.add(toPlace(place));
        }
        return places;
    }

    private Place toPlace(JsonNode place) {
        JsonNode location = place.path("location");
        return new Place(
                place.path("id").asString(),
                place.path("displayName").path("text").asString(),
                location.path("latitude").asDouble(),
                location.path("longitude").asDouble());
    }

    private Map<String, Double> point(double latitude, double longitude) {
        return Map.of("latitude", latitude, "longitude", longitude);
    }
}
