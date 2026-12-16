package com.buybeacon.backend.client;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class GooglePlacesClient {

    static final String REQUESTS_METRIC = "places.api.requests";

    private static final Logger logger = LoggerFactory.getLogger(GooglePlacesClient.class);
    private static final String NEARBY_SEARCH_URL = "https://places.googleapis.com/v1/places:searchNearby";
    private static final String TEXT_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText";
    private static final String FIELDS = "places.id,places.displayName,places.location";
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
                .defaultHeader("X-Goog-FieldMask", FIELDS)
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

    private List<Place> search(String query, String url, Map<String, Object> request) {
        long start = System.nanoTime();
        String outcome = "error";
        try {
            JsonNode response = restTemplate.postForObject(url, request, JsonNode.class);
            outcome = "success";
            return toPlaces(response);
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
            JsonNode location = place.path("location");
            places.add(new Place(
                    place.path("id").asString(),
                    place.path("displayName").path("text").asString(),
                    location.path("latitude").asDouble(),
                    location.path("longitude").asDouble()));
        }
        return places;
    }

    private Map<String, Double> point(double latitude, double longitude) {
        return Map.of("latitude", latitude, "longitude", longitude);
    }
}
