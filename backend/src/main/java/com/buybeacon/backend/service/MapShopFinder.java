package com.buybeacon.backend.service;

import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.dto.MapShopDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
public class MapShopFinder {

    private static final int RADIUS_METERS = 150;
    private static final int MAX_SHOPS = 20;
    private static final int MAX_LINK_METERS = 300;
    private static final Pattern OSM_ID = Pattern.compile("osm:(node|way|relation):(\\d+)");

    private final OpenStreetMapOverpassClient osm;
    private final boolean enabled;

    public MapShopFinder(OpenStreetMapOverpassClient osm,
                         @Value("${openstreetmap.overpass.enabled:true}") boolean enabled) {
        this.osm = osm;
        this.enabled = enabled;
    }

    public List<MapShopDto> findAround(Double latitude, Double longitude, String name) {
        Coordinates.requireValid(latitude, longitude);
        return readAround(latitude, longitude)
                .sorted(Comparator.comparing(shop -> !ShopNames.areSimilar(shop.name(), name)))
                .limit(MAX_SHOPS)
                .toList();
    }

    List<MapShopDto> findSimilar(String name, double latitude, double longitude) {
        return readAround(latitude, longitude).filter(shop -> ShopNames.areSimilar(shop.name(), name)).toList();
    }

    private Stream<MapShopDto> readAround(double latitude, double longitude) {
        return read(shops("nwr" + around(RADIUS_METERS, latitude, longitude))).stream()
                .map(store -> toDto(store, latitude, longitude))
                .sorted(Comparator.comparingInt(MapShopDto::distanceMeters));
    }

    public boolean isNear(String shopId, double latitude, double longitude) {
        Matcher id = OSM_ID.matcher(shopId);
        return id.matches() && read(shops(
                id.group(1) + "(" + id.group(2) + ")" + around(MAX_LINK_METERS, latitude, longitude))).stream()
                .anyMatch(store -> store.sourceId().equals(shopId));
    }

    private List<PhysicalStoreCandidate> read(String query) {
        if (!enabled) {
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
        try {
            return OpenStreetMapPhysicalStoreDiscoveryService.namedStores(osm.execute(query));
        } catch (RestClientException | IllegalStateException e) {
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
    }

    private String shops(String elements) {
        return "[out:json][timeout:10];(" + elements + "[shop];" + elements + "[amenity=pharmacy];);out center tags;";
    }

    private String around(int meters, double latitude, double longitude) {
        return String.format(Locale.ROOT, "(around:%d,%.7f,%.7f)", meters, latitude, longitude);
    }

    private MapShopDto toDto(PhysicalStoreCandidate store, double latitude, double longitude) {
        double distance = CityBoundary.distance(latitude, longitude, store.latitude(), store.longitude());
        return new MapShopDto(store.sourceId(), store.name(), store.latitude(), store.longitude(),
                (int) Math.round(distance));
    }
}
