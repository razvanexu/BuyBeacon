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

@Service
public class MapShopFinder {

    private static final int RADIUS_METERS = 150;
    private static final int MAX_SHOPS = 20;

    private final OpenStreetMapOverpassClient osm;
    private final boolean enabled;

    public MapShopFinder(OpenStreetMapOverpassClient osm,
                         @Value("${openstreetmap.overpass.enabled:true}") boolean enabled) {
        this.osm = osm;
        this.enabled = enabled;
    }

    public List<MapShopDto> findAround(Double latitude, Double longitude) {
        Coordinates.requireValid(latitude, longitude);
        if (!enabled) {
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
        try {
            return OpenStreetMapPhysicalStoreDiscoveryService.namedStores(osm.execute(query(latitude, longitude)))
                    .stream()
                    .map(store -> toDto(store, latitude, longitude))
                    .sorted(Comparator.comparingInt(MapShopDto::distanceMeters))
                    .limit(MAX_SHOPS)
                    .toList();
        } catch (RestClientException | IllegalStateException e) {
            throw new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        }
    }

    private String query(double latitude, double longitude) {
        String around = String.format(Locale.ROOT, "(around:%d,%.7f,%.7f)", RADIUS_METERS, latitude, longitude);
        return "[out:json][timeout:10];(nwr" + around + "[shop];nwr" + around
                + "[amenity=pharmacy];);out center tags;";
    }

    private MapShopDto toDto(PhysicalStoreCandidate store, double latitude, double longitude) {
        double distance = CityBoundary.distance(latitude, longitude, store.latitude(), store.longitude());
        return new MapShopDto(store.sourceId(), store.name(), store.latitude(), store.longitude(),
                (int) Math.round(distance));
    }
}
