package com.buybeacon.backend.service;

import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.dto.MapShopDto;
import com.buybeacon.backend.dto.StorePlaceDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Service
public class StorePlaceFinder {

    private static final Logger logger = LoggerFactory.getLogger(StorePlaceFinder.class);
    private static final int MAX_LENGTH = 255;
    private static final double SAME_PLACE_METERS = 300;
    private static final double SAME_POSTAL_CODE_METERS = 1_000;
    private static final int SAME_SHOP_METERS = 75;

    private final NominatimClient openStreetMap;
    private final MapShopFinder mapShopFinder;

    public StorePlaceFinder(NominatimClient openStreetMap, MapShopFinder mapShopFinder) {
        this.openStreetMap = openStreetMap;
        this.mapShopFinder = mapShopFinder;
    }

    public StorePlaceDto find(String name, String address) {
        String storeName = valid(name);
        WrittenAddress written = new WrittenAddress(valid(address));
        List<Found> places = read(() -> openStreetMap.findAddress(written.forMapSearch()));
        if (places.isEmpty()) {
            throw new ApiException(ErrorCode.ADDRESS_NOT_FOUND);
        }
        return written.postalCode()
                .flatMap(postalCode -> exactPlace(places, written, postalCode))
                .map(place -> withShop(place, storeName))
                .orElseGet(() -> new StorePlaceDto(
                        places.getFirst().latitude(), places.getFirst().longitude(), false, null, false));
    }

    private Optional<Found> exactPlace(List<Found> places, WrittenAddress written, String postalCode) {
        List<Found> onThisStreet = places.stream().filter(place -> place.address().fits(written)).toList();
        List<Found> fitting = hasNumberOf(written, onThisStreet)
                ? atPostalCode(postalCode, onThisStreet, written) : List.of();
        return fitting.stream()
                .filter(place -> place.address().hasNumberOf(written))
                .findFirst()
                .filter(exact -> fitting.stream().allMatch(other ->
                        other.address().isOnTheSameStreetAs(exact.address())
                                && (other.isWithin(SAME_PLACE_METERS, exact) || !other.address().hasNumberOf(written))));
    }

    private List<Found> atPostalCode(String postalCode, List<Found> places, WrittenAddress written) {
        List<Found> sameCode = places.stream().filter(place -> place.hasPostalCode(postalCode)).toList();
        if (hasNumberOf(written, sameCode)) {
            return sameCode;
        }
        return read(() -> openStreetMap.findPostalCode(postalCode)).stream()
                .filter(center -> center.hasPostalCode(postalCode))
                .findFirst()
                .map(center -> places.stream().filter(place -> place.isWithin(SAME_POSTAL_CODE_METERS, center)).toList())
                .orElse(List.of());
    }

    private static boolean hasNumberOf(WrittenAddress written, List<Found> places) {
        return places.stream().anyMatch(place -> place.address().hasNumberOf(written));
    }

    private StorePlaceDto withShop(Found place, String name) {
        List<MapShopDto> similar = shopsLike(name, place);
        List<MapShopDto> same = similar.stream().filter(shop -> ShopNames.isShopOf(name, shop.name())).toList();
        boolean isClear = same.size() == 1 && same.getFirst().distanceMeters() <= SAME_SHOP_METERS;
        return new StorePlaceDto(place.latitude(), place.longitude(), true,
                isClear ? same.getFirst().shopId() : null, !isClear && !similar.isEmpty());
    }

    private String valid(String text) {
        return TextInput.singleLine(text, MAX_LENGTH)
                .orElseThrow(() -> new ApiException(ErrorCode.MALFORMED_REQUEST));
    }

    private List<Found> read(Supplier<JsonNode> question) {
        try {
            JsonNode found = question.get();
            return found == null ? List.of() : found.valueStream().map(Found::from).toList();
        } catch (RestClientException | NumberFormatException e) {
            logger.warn("OpenStreetMap store search failed: {}", e.getMessage());
            throw new ApiException(ErrorCode.MAP_UNAVAILABLE);
        }
    }

    private List<MapShopDto> shopsLike(String name, Found place) {
        try {
            return mapShopFinder.findSimilar(name, place.latitude(), place.longitude());
        } catch (ApiException e) {
            if (e.getCode() == ErrorCode.SHOP_DETAILS_UNAVAILABLE) {
                throw new ApiException(ErrorCode.MAP_UNAVAILABLE);
            }
            throw e;
        }
    }

    private record Found(double latitude, double longitude, AddressOnMap address) {

        static Found from(JsonNode place) {
            return new Found(
                    Double.parseDouble(place.path("lat").asString()),
                    Double.parseDouble(place.path("lon").asString()),
                    AddressOnMap.from(place.path("address")));
        }

        boolean isWithin(double meters, Found other) {
            return CityBoundary.distance(latitude, longitude, other.latitude, other.longitude) <= meters;
        }

        boolean hasPostalCode(String postalCode) {
            return address.postalCode().equals(postalCode);
        }
    }
}
