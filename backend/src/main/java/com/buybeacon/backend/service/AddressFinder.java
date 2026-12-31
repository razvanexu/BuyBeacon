package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.dto.AddressPlaceDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.Optional;
import java.util.stream.Stream;

@Service
public class AddressFinder {

    private static final Logger logger = LoggerFactory.getLogger(AddressFinder.class);
    private static final int MAX_LENGTH = 255;
    private static final double ROMANIA_SOUTH = 43.6;
    private static final double ROMANIA_WEST = 20.2;
    private static final double ROMANIA_NORTH = 48.3;
    private static final double ROMANIA_EAST = 29.8;

    private final NominatimClient openStreetMap;
    private final GooglePlacesClient google;
    private final CompanyGoogleLimiter googleLimiter;

    public AddressFinder(NominatimClient openStreetMap, GooglePlacesClient google,
                         CompanyGoogleLimiter googleLimiter) {
        this.openStreetMap = openStreetMap;
        this.google = google;
        this.googleLimiter = googleLimiter;
    }

    public AddressPlaceDto find(long companyId, String text) {
        String address = TextInput.singleLine(text, MAX_LENGTH)
                .orElseThrow(() -> new ApiException(ErrorCode.MALFORMED_REQUEST));
        Optional<AddressPlaceDto> onOpenStreetMap = findOnOpenStreetMap(address);
        return onOpenStreetMap.filter(AddressPlaceDto::exact)
                .or(() -> findOnGoogle(companyId, address))
                .or(() -> onOpenStreetMap)
                .orElseThrow(() -> new ApiException(ErrorCode.ADDRESS_NOT_FOUND));
    }

    private Optional<AddressPlaceDto> findOnOpenStreetMap(String address) {
        WrittenAddress written = new WrittenAddress(address);
        try {
            JsonNode found = openStreetMap.findAddress(written.forMapSearch());
            return found == null || found.isEmpty() ? Optional.empty() : Optional.of(toPlace(found.get(0), written));
        } catch (RestClientException | NumberFormatException e) {
            logger.warn("OpenStreetMap address search failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private AddressPlaceDto toPlace(JsonNode found, WrittenAddress written) {
        JsonNode parts = found.path("address");
        String number = parts.path("house_number").asString("");
        boolean exact = written.numbers(parts.path("road").asString("")).stream()
                .anyMatch(own -> WrittenAddress.isSameNumber(own.value(), number));
        return new AddressPlaceDto(
                Double.parseDouble(found.path("lat").asString()),
                Double.parseDouble(found.path("lon").asString()),
                exact,
                exact ? locality(parts) : null);
    }

    private String locality(JsonNode parts) {
        return Stream.of("city", "town", "village", "municipality")
                .map(kind -> parts.path(kind).asString(""))
                .filter(name -> !name.isBlank())
                .findFirst()
                .orElse(null);
    }

    private Optional<AddressPlaceDto> findOnGoogle(long companyId, String address) {
        if (!googleLimiter.tryUse(companyId)) {
            return Optional.empty();
        }
        try {
            return google.searchByName(address, ROMANIA_SOUTH, ROMANIA_WEST, ROMANIA_NORTH, ROMANIA_EAST).stream()
                    .findFirst()
                    .map(place -> new AddressPlaceDto(place.latitude(), place.longitude(), false, null));
        } catch (RestClientException | IllegalStateException e) {
            logger.warn("Google address search failed: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
