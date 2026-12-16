package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.model.ShopTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

@Service
public class WebSearchServiceImp implements WebSearchService {
    private static final Logger logger = LoggerFactory.getLogger(WebSearchServiceImp.class);

    // Words that describe a kind of shop rather than identify one (Romanian and English,
    // diacritics already stripped), so they can't make two nearby shops look like one.
    private static final Set<String> GENERIC_NAME_WORDS = Set.of(
            "magazin", "magazinul", "alimentar", "alimentara", "market", "minimarket",
            "supermarket", "hypermarket", "store", "shop", "nonstop", "non", "stop",
            "express", "extra", "city", "bacania", "carmangeria",
            "srl", "sa", "si", "and", "the", "de", "la");
    private static final int MIN_DISTINCTIVE_LENGTH = 4;

    static final String MIN_OSM_SHOPS_KEY = "places.min-osm-shops";
    static final int DEFAULT_MIN_OSM_SHOPS = 5;
    private static final double NEARBY_METERS = 1_000;

    private final GooglePlacesClient googlePlacesClient;
    private final PhysicalStoreDiscoveryService physicalStoreDiscoveryService;
    private final PlacesUsageService placesUsageService;
    private final AppSettingsService appSettingsService;

    @Autowired
    public WebSearchServiceImp(GooglePlacesClient googlePlacesClient,
                               PhysicalStoreDiscoveryService physicalStoreDiscoveryService,
                               PlacesUsageService placesUsageService,
                               AppSettingsService appSettingsService) {
        this.googlePlacesClient = googlePlacesClient;
        this.physicalStoreDiscoveryService = physicalStoreDiscoveryService;
        this.placesUsageService = placesUsageService;
        this.appSettingsService = appSettingsService;
    }

    @Override
    public List<DiscoveredShop> findShopLocations(ShopTypes shopTypes, Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            logger.warn("Cannot search shops without coordinates");
            return List.of();
        }
        if (!shopTypes.searchable()) {
            return List.of();
        }

        List<DiscoveredShop> osmShops = physicalStoreDiscoveryService
                .findNearby(shopTypes.osmTags(), latitude, longitude).stream()
                .map(store -> new DiscoveredShop(
                        store.name(), store.latitude(), store.longitude(), store.sourceId()))
                .toList();
        if (hasEnoughShopsNearby(osmShops, latitude, longitude)) {
            return osmShops;
        }

        Map<String, DiscoveredShop> shopsByKey = new LinkedHashMap<>();
        osmShops.forEach(shop -> shopsByKey.put(shop.identityKey(), shop));
        for (DiscoveredShop place : findPlaces(shopTypes, latitude, longitude)) {
            if (osmShops.stream().noneMatch(osmShop -> samePhysicalStore(osmShop, place))) {
                shopsByKey.putIfAbsent(place.identityKey(), place);
            }
        }
        logger.info("Found {} shops in OpenStreetMap, {} after adding Places", osmShops.size(), shopsByKey.size());
        return new ArrayList<>(shopsByKey.values());
    }

    private boolean hasEnoughShopsNearby(List<DiscoveredShop> shops, double latitude, double longitude) {
        long nearby = shops.stream()
                .filter(shop -> distanceMeters(latitude, longitude, shop.latitude(), shop.longitude())
                        <= NEARBY_METERS)
                .count();
        return nearby >= appSettingsService.positiveNumber(MIN_OSM_SHOPS_KEY, DEFAULT_MIN_OSM_SHOPS);
    }

    private List<DiscoveredShop> findPlaces(ShopTypes shopTypes, double latitude, double longitude) {
        List<DiscoveredShop> places = new ArrayList<>();
        if (!shopTypes.placesTypes().isEmpty()) {
            places.addAll(searchPlaces(
                    () -> googlePlacesClient.findNearbyPlaces(shopTypes.placesTypes(), latitude, longitude)));
        }
        for (String keyword : shopTypes.placesKeywords()) {
            places.addAll(searchPlaces(
                    () -> googlePlacesClient.findNearbyPlacesByKeyword(keyword, latitude, longitude)));
        }
        return places;
    }

    /**
     * Avoids duplicate pins when the same branch exists in both Places and OSM.
     * Name alone is not an identity (chains reuse it), so proximity is required too.
     * Sources rarely spell a shop identically ("SuperMercato" vs "SuperMercato - Magazin
     * Italian Banu Manta", "Băcănia János Bácsi" vs "Băcănia Janos Bacsi"), so names only
     * need to overlap: one contains the other, or they share a distinctive word. Generic
     * words are ignored, otherwise e.g. "Mic magazin" would swallow every "... Magazin"
     * next door.
     */
    private boolean samePhysicalStore(DiscoveredShop first, DiscoveredShop second) {
        if (!first.hasCoordinates() || !second.hasCoordinates()) {
            return false;
        }
        if (distanceMeters(first.latitude(), first.longitude(), second.latitude(), second.longitude()) > 75) {
            return false;
        }
        return namesOverlap(first.name(), second.name());
    }

    boolean namesOverlap(String firstName, String secondName) {
        // Checked before dropping generic words: "Shop & Go" and "Shop&Go" would
        // otherwise reduce to "go" vs "shopgo".
        String firstFull = String.join("", words(firstName));
        if (!firstFull.isEmpty() && firstFull.equals(String.join("", words(secondName)))) {
            return true;
        }
        List<String> firstWords = distinctiveWords(firstName);
        List<String> secondWords = distinctiveWords(secondName);
        String first = String.join("", firstWords);
        String second = String.join("", secondWords);
        if (first.isEmpty() || second.isEmpty()) {
            return false;
        }
        if (first.equals(second)) {
            return true;
        }
        String shorter = first.length() <= second.length() ? first : second;
        String longer = shorter == first ? second : first;
        if (shorter.length() >= MIN_DISTINCTIVE_LENGTH && longer.contains(shorter)) {
            return true;
        }
        return firstWords.stream()
                .filter(word -> word.length() >= MIN_DISTINCTIVE_LENGTH)
                .anyMatch(secondWords::contains);
    }

    private List<String> distinctiveWords(String name) {
        return words(name).stream()
                .filter(word -> !GENERIC_NAME_WORDS.contains(word))
                .toList();
    }

    // Lowercased, diacritics stripped, punctuation inside words dropped ("Lu-Jo" ->
    // "lujo", "Shop&Go" -> "shopgo").
    private List<String> words(String name) {
        if (name == null) {
            return List.of();
        }
        String folded = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[-&'.]", "");
        return Arrays.stream(folded.split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty())
                .toList();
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

    private List<DiscoveredShop> searchPlaces(Supplier<List<Place>> search) {
        try {
            if (!placesUsageService.tryUse()) {
                return List.of();
            }
            return search.get().stream()
                    .map(place -> new DiscoveredShop(
                            place.name(), place.latitude(), place.longitude(), place.id()))
                    .toList();
        } catch (Exception e) {
            logger.error("Places search failed", e);
            return List.of();
        }
    }
}
