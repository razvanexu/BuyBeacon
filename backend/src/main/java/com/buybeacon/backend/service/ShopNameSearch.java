package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.dto.ShopNameRequest;
import com.buybeacon.backend.dto.ShopNameResult;
import com.buybeacon.backend.dto.ShopResponseDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.MapCell;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ShopNameSearch {
    private final OpenStreetMapOverpassClient osm;
    private final ShopAreaCacheService cache;
    private final GooglePlacesClient google;
    private final PlacesUsageService usage;
    private final boolean enabled;

    public ShopNameSearch(OpenStreetMapOverpassClient osm,
                          ShopAreaCacheService cache, GooglePlacesClient google, PlacesUsageService usage,
                          @Value("${openstreetmap.overpass.enabled:true}") boolean enabled) {
        this.osm = osm;
        this.cache = cache;
        this.google = google;
        this.usage = usage;
        this.enabled = enabled;
    }

    public ShopNameResult find(ShopNameRequest request) {
        String query = key(request.name());
        if (!enabled) throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        try {
            Area area = area(request);
            List<PhysicalStoreCandidate> stores = stores(area, query);
            Map<String, DiscoveredShop> matches = new LinkedHashMap<>();
            for (var store : stores) {
                add(matches, new DiscoveredShop(store.name(), store.latitude(), store.longitude(), store.sourceId()));
            }
            if (matches.isEmpty()) {
                if (!usage.tryUse()) throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
                for (var place : google.searchByName(request.name().strip(), area.south, area.west, area.north, area.east)) {
                    if (place.id() != null && !place.id().isBlank() && place.name() != null && !place.name().isBlank()
                            && area.contains(place.latitude(), place.longitude())) {
                        add(matches, new DiscoveredShop(place.name(), place.latitude(), place.longitude(), place.id()));
                    }
                }
            }
            var shops = matches.values().stream()
                    .sorted(Comparator.comparingDouble(s -> area.distance(s.latitude(), s.longitude())))
                    .map(s -> new ShopResponseDto(s.name(), s.latitude(), s.longitude(), List.of(),
                            s.source(), "NAME_MATCH", s.shopId(), null)).toList();
            return new ShopNameResult(area.lat, area.lon, shops);
        } catch (RestClientException | IllegalStateException e) {
            // An incomplete Overpass response is not evidence of zero matches.
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
    }

    private void add(Map<String, DiscoveredShop> matches, DiscoveredShop shop) {
        matches.putIfAbsent(shop.identityKey(), shop);
    }

    private List<PhysicalStoreCandidate> stores(Area area, String query) {
        var cell = MapCell.of(area.lat, area.lon);
        // Cache a slightly larger box, never the device's exact coordinates.
        // Recheck the requested radius or viewport even on a cache hit.
        String box = "(" + Math.floor(area.south * 100) / 100 + "," + Math.floor(area.west * 100) / 100
                + "," + Math.ceil(area.north * 100) / 100 + "," + Math.ceil(area.east * 100) / 100 + ")";
        String cacheKey = "name:" + query + ":" + box;
        var hit = cache.find(cell, cacheKey, 10000).filter(CachedArea::fresh);
        if (hit.isPresent()) return inside(area, hit.get().stores());
        String filter = "[~\"^(name|brand|operator)$\"~\"" + pattern(query) + "\",i]";
        String q = "[out:json][timeout:10];(nwr" + box + "[shop]" + filter
                + ";nwr" + box + "[amenity=pharmacy]" + filter + ";);out center tags;";
        var stores = OpenStreetMapPhysicalStoreDiscoveryService.namedStores(execute(q));
        if (!stores.isEmpty()) cache.save(cell, cacheKey, 10000, stores);
        return inside(area, stores);
    }

    private List<PhysicalStoreCandidate> inside(Area area, List<PhysicalStoreCandidate> stores) {
        return stores.stream().filter(s -> area.contains(s.latitude(), s.longitude())).toList();
    }

    private JsonNode execute(String query) {
        JsonNode response = osm.execute(query);
        if (response == null || !response.path("elements").isArray() || response.has("remark")) {
            throw new IllegalStateException("Incomplete Overpass response");
        }
        return response;
    }

    private Area area(ShopNameRequest r) {
        boolean box = r.south() != null || r.north() != null || r.west() != null || r.east() != null;
        boolean gps = r.latitude() != null || r.longitude() != null;
        if ((box ? 1 : 0) + (gps ? 1 : 0) + (r.city() == null ? 0 : 1) != 1) throw invalid();
        if (box) {
            if (r.south() == null || r.west() == null || r.north() == null || r.east() == null) throw invalid();
            return new Area((r.south() + r.north()) / 2, (r.west() + r.east()) / 2,
                    r.south(), r.west(), r.north(), r.east(), false);
        }
        if (gps) {
            if (r.latitude() == null || r.longitude() == null) throw invalid();
            return Area.near(r.latitude(), r.longitude());
        }
        String city = pattern(key(r.city()));
        JsonNode nodes = execute("[out:json][timeout:10];node[place~\"^(city|town)$\"]"
                + "[name~\"^" + city + "$\",i];out 2;").path("elements");
        if (nodes.isEmpty()) throw new ApiException(ErrorCode.CITY_NOT_FOUND);
        JsonNode node = nodes.get(0);
        if (!node.path("lat").isNumber() || !node.path("lon").isNumber()) throw new IllegalStateException();
        return Area.near(node.path("lat").asDouble(), node.path("lon").asDouble());
    }

    private static ApiException invalid() {
        return new ApiException(ErrorCode.MALFORMED_REQUEST);
    }

    // Only letters and digits reach the generated Overpass regular expression.
    private String key(String value) {
        if (value == null || value.length() > 80) throw invalid();
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
        if (normalized.replace(" ", "").length() < 2) throw invalid();
        return normalized;
    }

    private String pattern(String key) {
        return key.chars().mapToObj(c -> switch (c) {
            case 'a' -> "[aăâĂÂ]";
            case 'i' -> "[iîÎ]";
            case 's' -> "[sșşȘŞ]";
            case 't' -> "[tțţȚŢ]";
            case ' ' -> "[^[:alnum:]]*";
            default -> Character.toString(c);
        }).collect(Collectors.joining());
    }

    private record Area(double lat, double lon, double south, double west, double north, double east, boolean circle) {
        Area {
            if (!(south >= -90 && north <= 90 && west >= -180 && east <= 180
                    && north > south && east > west && north - south <= 0.5 && east - west <= 1)) throw invalid();
        }

        static Area near(double lat, double lon) {
            double dy = Math.toDegrees(10000.0 / 6371000);
            double dx = dy / Math.cos(Math.toRadians(lat));
            return new Area(lat, lon, lat - dy, lon - dx, lat + dy, lon + dx, true);
        }

        boolean contains(double y, double x) {
            return y >= south && y <= north && x >= west && x <= east && (!circle || distance(y, x) <= 10000);
        }

        double distance(double y, double x) {
            double a = Math.pow(Math.sin(Math.toRadians(y - lat) / 2), 2)
                    + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(y))
                    * Math.pow(Math.sin(Math.toRadians(x - lon) / 2), 2);
            return 12742000 * Math.asin(Math.sqrt(a));
        }
    }
}
