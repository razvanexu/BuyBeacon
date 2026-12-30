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
    private final CompanyShopService companyShops;
    private final boolean enabled;

    public ShopNameSearch(OpenStreetMapOverpassClient osm,
                          ShopAreaCacheService cache, GooglePlacesClient google, PlacesUsageService usage,
                          CompanyShopService companyShops,
                          @Value("${openstreetmap.overpass.enabled:true}") boolean enabled) {
        this.osm = osm;
        this.cache = cache;
        this.google = google;
        this.usage = usage;
        this.companyShops = companyShops;
        this.enabled = enabled;
    }

    public ShopNameResult find(ShopNameRequest request) {
        String query = key(request.name());
        if (!enabled) throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        try {
            Area area = area(request);
            Map<String, DiscoveredShop> matches = new LinkedHashMap<>();
            addInside(area, matches, stores(area, query).stream()
                    .map(s -> new DiscoveredShop(s.name(), s.latitude(), s.longitude(), s.sourceId())).toList());
            if (matches.isEmpty()) {
                findPlaces(request.name().strip(), area, matches);
            }
            var shops = matches.values().stream()
                    .sorted(Comparator.comparingDouble(s -> area.distance(s.latitude(), s.longitude())))
                    .map(s -> new ShopResponseDto(s.name(), s.latitude(), s.longitude(), List.of(),
                            s.source(), "NAME_MATCH", s.shopId(), null, Map.of(), null)).toList();
            return new ShopNameResult(area.lat, area.lon, area.radiusMeters, shops);
        } catch (RestClientException | IllegalStateException e) {
            // An incomplete Overpass response is not evidence of zero matches.
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
    }

    private void findPlaces(String name, Area area, Map<String, DiscoveredShop> matches) {
        String token = null;
        do {
            if (!usage.tryUse()) throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
            var page = !area.city
                    ? new GooglePlacesClient.SearchPage(
                            google.searchByName(name, area.south, area.west, area.north, area.east), "")
                    : google.searchCityPage(name, area.south, area.west, area.north, area.east, token);
            addInside(area, matches, page.places().stream()
                    .filter(p -> p.id() != null && !p.id().isBlank() && p.name() != null && !p.name().isBlank())
                    .map(p -> new DiscoveredShop(p.name(), p.latitude(), p.longitude(), p.id())).toList());
            token = page.nextToken();
        } while (!token.isBlank());
    }

    private void addInside(Area area, Map<String, DiscoveredShop> matches, List<DiscoveredShop> found) {
        Map<String, DiscoveredShop> approvedPlaces = companyShops.findApprovedPlaces(
                found.stream().map(DiscoveredShop::identityKey).toList());
        found.stream()
                .map(s -> s.atPlaceFrom(approvedPlaces))
                .filter(s -> area.contains(s.latitude(), s.longitude()))
                .forEach(s -> matches.putIfAbsent(s.identityKey(), s));
    }

    private List<PhysicalStoreCandidate> stores(Area area, String query) {
        var cell = MapCell.of(area.lat, area.lon);
        // Cache a slightly larger box, never the device's exact coordinates.
        String box = "(" + Math.floor(area.south * 100) / 100 + "," + Math.floor(area.west * 100) / 100
                + "," + Math.ceil(area.north * 100) / 100 + "," + Math.ceil(area.east * 100) / 100 + ")";
        String cacheKey = "name:" + query + ":" + box;
        int cacheRadius = area.city ? area.radiusMeters : 10000;
        var hit = cache.find(cell, cacheKey, cacheRadius).filter(CachedArea::fresh);
        if (hit.isPresent()) return hit.get().stores();
        String filter = "[~\"^(name|brand|operator)$\"~\"" + pattern(query) + "\",i]";
        String q = "[out:json][timeout:10];(nwr" + box + "[shop]" + filter
                + ";nwr" + box + "[amenity=pharmacy]" + filter + ";);out center tags;";
        var stores = OpenStreetMapPhysicalStoreDiscoveryService.namedStores(execute(q));
        if (!stores.isEmpty()) cache.save(cell, cacheKey, cacheRadius, stores);
        return stores;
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
                    r.south(), r.west(), r.north(), r.east(), 0, false);
        }
        if (gps) {
            if (r.latitude() == null || r.longitude() == null) throw invalid();
            return Area.circle(r.latitude(), r.longitude(), 10000, false);
        }
        String city = key(r.city());
        // Bucharest is also a county-level unit. Never select a same-named county for another city.
        String levels = city.equals("bucuresti") ? "^(8|4)$" : "^8$";
        String name = "^((municipiul|ora[sșşȘŞ]ul) )?" + pattern(city) + "$";
        String query = "[out:json][timeout:10];rel[boundary=administrative][admin_level~\""
                + levels + "\"][~\"^(name|short_name|name:ro)$\"~\"" + name + "\",i];out geom 2;";
        JsonNode relations = execute(query).path("elements");
        if (relations.isEmpty()) throw new ApiException(ErrorCode.CITY_NOT_FOUND);
        JsonNode relation = relations.get(0);
        if (relations.size() > 1) {
            // Prefer a municipal boundary to its county-level counterpart.
            JsonNode other = relations.get(1);
            String firstLevel = relation.path("tags").path("admin_level").asString();
            String otherLevel = other.path("tags").path("admin_level").asString();
            if (firstLevel.equals(otherLevel)) throw new ApiException(ErrorCode.CITY_AMBIGUOUS);
            if (otherLevel.equals("8")) relation = other;
        }
        CityBoundary boundary = CityBoundary.from(relation);
        return Area.circle(boundary.latitude(), boundary.longitude(), boundary.radiusMeters(), true);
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

    private record Area(double lat, double lon, double south, double west, double north, double east,
                        int radiusMeters, boolean city) {
        Area {
            if (!(south >= -90 && north <= 90 && west >= -180 && east <= 180
                    && north > south && east > west && north - south <= (city ? 2 : 0.5)
                    && east - west <= (city ? 3 : 1))) throw invalid();
        }

        static Area circle(double lat, double lon, int radiusMeters, boolean city) {
            double angle = radiusMeters / 6371000.0;
            double dy = Math.toDegrees(angle);
            double dx = Math.toDegrees(Math.asin(Math.sin(angle) / Math.cos(Math.toRadians(lat))));
            return new Area(lat, lon, lat - dy, lon - dx, lat + dy, lon + dx, radiusMeters, city);
        }

        boolean contains(double y, double x) {
            return y >= south && y <= north && x >= west && x <= east
                    && (radiusMeters == 0 || distance(y, x) <= radiusMeters);
        }

        double distance(double y, double x) {
            return CityBoundary.distance(lat, lon, y, x);
        }
    }
}
