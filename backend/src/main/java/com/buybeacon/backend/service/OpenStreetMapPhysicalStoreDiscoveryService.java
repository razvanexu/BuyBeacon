package com.buybeacon.backend.service;

import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.model.MapCell;
import tools.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Discovers neighbourhood shops from OpenStreetMap. Queries only retail tags
 * representing customer-facing locations, then applies a defensive filter for
 * closed, private, warehouse, office and online-only entries.
 */
@Service
public class OpenStreetMapPhysicalStoreDiscoveryService implements PhysicalStoreDiscoveryService {
    private static final Logger logger = LoggerFactory.getLogger(OpenStreetMapPhysicalStoreDiscoveryService.class);

    private static final Set<String> REJECTED_SHOP_TYPES = Set.of(
            "vacant", "closed", "disused", "abandoned", "warehouse", "online", "pickup"
    );
    private static final Set<String> REJECTED_ACCESS = Set.of("private", "no");

    private static final int LOCK_COUNT = 64;

    private final OpenStreetMapOverpassClient overpassClient;
    private final ShopAreaCacheService shopAreaCacheService;
    private final CompanyShopService companyShopService;
    private final boolean enabled;
    private final int radiusMeters;
    private final int maxResults;
    private final Object[] locks = Stream.generate(Object::new).limit(LOCK_COUNT).toArray();

    public OpenStreetMapPhysicalStoreDiscoveryService(
            OpenStreetMapOverpassClient overpassClient,
            ShopAreaCacheService shopAreaCacheService,
            CompanyShopService companyShopService,
            @Value("${openstreetmap.overpass.enabled:true}") boolean enabled,
            @Value("${openstreetmap.overpass.radius-meters:2000}") int radiusMeters,
            @Value("${openstreetmap.overpass.max-results:40}") int maxResults) {
        this.overpassClient = overpassClient;
        this.shopAreaCacheService = shopAreaCacheService;
        this.companyShopService = companyShopService;
        this.enabled = enabled;
        this.radiusMeters = Math.max(100, radiusMeters);
        this.maxResults = Math.max(1, maxResults);
    }

    @Override
    public List<PhysicalStoreCandidate> findNearby(List<String> osmTags, double latitude, double longitude) {
        return findAllNearby(osmTags, latitude, longitude).stream().limit(maxResults).toList();
    }

    @Override
    public List<PhysicalStoreCandidate> findAllNearby(List<String> osmTags, double latitude, double longitude) {
        if (!enabled || osmTags.isEmpty() || !validCoordinates(latitude, longitude)) {
            return List.of();
        }

        Area area = new Area(MapCell.of(latitude, longitude), String.join(",", new TreeSet<>(osmTags)));
        List<PhysicalStoreCandidate> stores = findInArea(area);
        Map<String, DiscoveredShop> approvedPlaces = companyShopService.findApprovedPlaces(
                stores.stream().map(PhysicalStoreCandidate::sourceId).toList());
        return stores.stream()
                .map(store -> store.atPlaceFrom(approvedPlaces))
                .filter(store -> distanceMeters(
                        latitude, longitude, store.latitude(), store.longitude()) <= radiusMeters)
                .sorted(Comparator.comparingDouble(store -> distanceMeters(
                        latitude, longitude, store.latitude(), store.longitude())))
                .toList();
    }

    private List<PhysicalStoreCandidate> findInArea(Area area) {
        Optional<CachedArea> cached = readCache(area);
        if (cached.isPresent() && cached.get().fresh()) {
            return cached.get().stores();
        }
        synchronized (locks[Math.floorMod(area.hashCode(), locks.length)]) {
            cached = readCache(area);
            if (cached.isPresent() && cached.get().fresh()) {
                return cached.get().stores();
            }
            List<PhysicalStoreCandidate> expired = cached.map(CachedArea::stores).orElse(List.of());
            return fetch(area).orElse(expired);
        }
    }

    private Optional<List<PhysicalStoreCandidate>> fetch(Area area) {
        List<String> osmTags = List.of(area.osmTags().split(","));
        List<PhysicalStoreCandidate> stores;
        try {
            String query = buildQuery(osmTags, area.cell().centerLatitude(), area.cell().centerLongitude());
            stores = parseCandidates(overpassClient.execute(query), osmTags);
        } catch (Exception e) {
            // OSM is an optional enrichment source. Its availability must not
            // make the primary shop-search request fail.
            logger.warn("OpenStreetMap shop discovery failed for tags {}: {}", osmTags, e.getMessage());
            return Optional.empty();
        }
        try {
            shopAreaCacheService.save(area.cell(), area.osmTags(), areaRadiusMeters(), stores);
        } catch (Exception e) {
            logger.warn("Could not save the shops of {}: {}", area, e.getMessage());
        }
        return Optional.of(stores);
    }

    private Optional<CachedArea> readCache(Area area) {
        try {
            return shopAreaCacheService.find(area.cell(), area.osmTags(), areaRadiusMeters());
        } catch (Exception e) {
            logger.warn("Could not read the shops of {}: {}", area, e.getMessage());
            return Optional.empty();
        }
    }

    private int areaRadiusMeters() {
        return radiusMeters + MapCell.CORNER_DISTANCE_METERS;
    }

    String buildQuery(List<String> osmTags, double latitude, double longitude) {
        Map<String, Set<String>> valuesByKey = new TreeMap<>();
        for (String osmTag : osmTags) {
            String[] keyAndValue = osmTag.split("=", 2);
            valuesByKey.computeIfAbsent(keyAndValue[0], key -> new TreeSet<>()).add(keyAndValue[1]);
        }
        String around = "(around:" + areaRadiusMeters() + "," + latitude + "," + longitude + ")";
        StringBuilder query = new StringBuilder("[out:json][timeout:10];(");
        valuesByKey.forEach((key, values) -> query.append("nwr").append(around)
                .append("[\"").append(key).append("\"~\"^(").append(String.join("|", values)).append(")$\"];"));
        return query.append(");out center tags;").toString();
    }

    static List<PhysicalStoreCandidate> namedStores(JsonNode response) {
        return parseCandidates(response, List.of());
    }

    private static List<PhysicalStoreCandidate> parseCandidates(JsonNode response, List<String> osmTags) {
        if (response == null || !response.path("elements").isArray()) {
            throw new IllegalStateException("Overpass returned no list of elements");
        }
        String remark = response.path("remark").asString();
        if (remark.contains("error")) {
            throw new IllegalStateException(remark);
        }

        Map<String, PhysicalStoreCandidate> unique = new LinkedHashMap<>();
        for (JsonNode element : response.path("elements")) {
            JsonNode tags = element.path("tags");
            if (!isCustomerFacingPhysicalStore(tags, osmTags)) {
                continue;
            }

            Double latitude = coordinate(element, "lat");
            Double longitude = coordinate(element, "lon");
            if (latitude == null || longitude == null || !validCoordinates(latitude, longitude)) {
                continue;
            }

            String elementType = element.path("type").asString();
            String elementId = element.path("id").asString();
            if (elementType.isBlank() || elementId.isBlank()) {
                continue;
            }

            String storeType = storeType(tags);
            String sourceId = "osm:" + elementType + ":" + elementId;
            String name = firstNonBlank(
                    tags.path("name").asString(),
                    tags.path("brand").asString(),
                    tags.path("operator").asString(),
                    fallbackName(storeType));
            unique.putIfAbsent(sourceId, new PhysicalStoreCandidate(
                    sourceId, name, latitude, longitude, storeType, "openstreetmap"));
        }

        return List.copyOf(unique.values());
    }

    private static boolean isCustomerFacingPhysicalStore(JsonNode tags, List<String> osmTags) {
        if (!tags.isObject()) {
            return false;
        }
        String shopType = tags.path("shop").asString().toLowerCase(Locale.ROOT);
        if (!osmTags.isEmpty() && osmTags.stream().noneMatch(osmTag -> hasTag(tags, osmTag))) {
            return false;
        }
        if (REJECTED_SHOP_TYPES.contains(shopType)
                || REJECTED_ACCESS.contains(tags.path("access").asString().toLowerCase(Locale.ROOT))) {
            return false;
        }
        return !hasTruthyTag(tags, "disused")
                && !hasTruthyTag(tags, "abandoned")
                && !hasTruthyTag(tags, "demolished")
                && !hasTruthyTag(tags, "construction")
                && !tags.has("disused:shop")
                && !tags.has("abandoned:shop")
                && !tags.has("office")
                && !tags.has("warehouse")
                && !"yes".equalsIgnoreCase(tags.path("online_only").asString());
    }

    private static boolean hasTag(JsonNode tags, String osmTag) {
        String[] keyAndValue = osmTag.split("=", 2);
        return keyAndValue[1].equalsIgnoreCase(tags.path(keyAndValue[0]).asString());
    }

    private static boolean hasTruthyTag(JsonNode tags, String key) {
        String value = tags.path(key).asString();
        return "yes".equalsIgnoreCase(value) || "true".equalsIgnoreCase(value);
    }

    private static String storeType(JsonNode tags) {
        String shop = tags.path("shop").asString();
        return shop.isBlank() ? tags.path("amenity").asString() : shop;
    }

    private static Double coordinate(JsonNode element, String field) {
        JsonNode direct = element.get(field);
        if (direct != null && direct.isNumber()) {
            return direct.asDouble();
        }
        JsonNode centered = element.path("center").get(field);
        return centered != null && centered.isNumber() ? centered.asDouble() : null;
    }

    private static String fallbackName(String storeType) {
        return switch (storeType) {
            case "supermarket", "convenience", "grocery", "deli", "greengrocer" -> "Magazin alimentar";
            case "hardware", "doityourself", "trade", "building_materials" -> "Magazin de bricolaj";
            case "chemist", "pharmacy" -> "Farmacie";
            case "electronics", "electrical", "computer", "mobile_phone" -> "Magazin de electronice";
            case "clothes", "shoes", "fashion", "second_hand" -> "Magazin de îmbrăcăminte";
            case "pet" -> "Magazin pentru animale";
            case "books", "stationery" -> "Librărie";
            default -> "Magazin local";
        };
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "Magazin local";
    }

    private static boolean validCoordinates(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= -90 && latitude <= 90
                && longitude >= -180 && longitude <= 180;
    }

    private double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadius = 6_371_000;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record Area(MapCell cell, String osmTags) {
    }
}
