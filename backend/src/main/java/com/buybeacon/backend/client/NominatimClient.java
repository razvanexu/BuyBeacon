package com.buybeacon.backend.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;

@Service
public class NominatimClient {

    private static final long PAUSE_NANOS = Duration.ofSeconds(1).toNanos();

    private final RestTemplate restTemplate;
    private final String endpoint;
    private long lastRequest = System.nanoTime() - PAUSE_NANOS;

    public NominatimClient(
            RestTemplateBuilder restTemplateBuilder,
            @Value("${openstreetmap.nominatim.url:https://nominatim.openstreetmap.org}") String endpoint) {
        this.restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofSeconds(5))
                .defaultHeader("User-Agent", "BuyBeacon/1.0")
                .defaultHeader("Accept-Language", "ro")
                .build();
        this.endpoint = endpoint;
    }

    public JsonNode findAddress(String address) {
        return get(request("/search")
                .queryParam("q", "{address}")
                .queryParam("limit", 1)
                .queryParam("countrycodes", "ro")
                .encode()
                .buildAndExpand(address)
                .toUri());
    }

    public JsonNode addressAt(double latitude, double longitude) {
        return get(request("/reverse")
                .queryParam("lat", latitude)
                .queryParam("lon", longitude)
                .queryParam("layer", "address")
                .build()
                .toUri());
    }

    private UriComponentsBuilder request(String path) {
        return UriComponentsBuilder.fromUriString(endpoint)
                .path(path)
                .queryParam("format", "jsonv2")
                .queryParam("addressdetails", 1);
    }

    private synchronized JsonNode get(URI uri) {
        waitForTurn();
        try {
            return restTemplate.getForObject(uri, JsonNode.class);
        } finally {
            lastRequest = System.nanoTime();
        }
    }

    private void waitForTurn() {
        long remaining;
        while ((remaining = lastRequest + PAUSE_NANOS - System.nanoTime()) > 0) {
            LockSupport.parkNanos(remaining);
        }
    }
}
