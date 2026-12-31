package com.buybeacon.backend.service;

import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.dto.AddressCheckDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.AddressDifference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class AddressChecker {

    private static final Logger logger = LoggerFactory.getLogger(AddressChecker.class);
    private static final int MAX_LENGTH = 255;

    private final NominatimClient openStreetMap;

    public AddressChecker(NominatimClient openStreetMap) {
        this.openStreetMap = openStreetMap;
    }

    public AddressCheckDto check(String text, Double latitude, Double longitude) {
        WrittenAddress address = TextInput.singleLine(text, MAX_LENGTH)
                .map(WrittenAddress::new)
                .orElseThrow(() -> new ApiException(ErrorCode.MALFORMED_REQUEST));
        Coordinates.requireValid(latitude, longitude);
        return read(latitude, longitude)
                .map(place -> compare(address, place, isInside(place, latitude, longitude)))
                .orElse(AddressCheckDto.SAME);
    }

    private Optional<JsonNode> read(double latitude, double longitude) {
        try {
            return Optional.ofNullable(openStreetMap.addressAt(latitude, longitude));
        } catch (RestClientException e) {
            logger.warn("OpenStreetMap address check failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private AddressCheckDto compare(WrittenAddress address, JsonNode place, boolean isInside) {
        JsonNode onMap = place.path("address");
        List<String> localities = Stream.of("city", "town", "village", "hamlet", "suburb", "municipality")
                .map(kind -> onMap.path(kind).asString(""))
                .filter(WrittenAddress::hasNameWords)
                .toList();
        boolean isCommuneUnknown = address.namesOnlyTheCommune() && !onMap.has("municipality");
        if (!localities.isEmpty() && !isCommuneUnknown
                && localities.stream().noneMatch(address::mentionsAnyWordOf)) {
            return new AddressCheckDto(AddressDifference.LOCALITY, localities.getFirst(), null);
        }

        String number = onMap.path("house_number").asString("");
        if (number.isBlank() || !isInside) {
            return AddressCheckDto.SAME;
        }
        String street = onMap.path("road").asString(onMap.path("square").asString(""));
        return switch (address.compareStreet(street)) {
            case ANOTHER -> new AddressCheckDto(AddressDifference.STREET, street, null);
            case SAME -> compareNumbers(address, street, number);
            case UNKNOWN -> AddressCheckDto.SAME;
        };
    }

    private AddressCheckDto compareNumbers(WrittenAddress address, String street, String numberOnMap) {
        List<WrittenAddress.Number> written = address.numbers(street);
        if (written.size() != 1 || WrittenAddress.isSameNumber(written.getFirst().value(), numberOnMap)) {
            return AddressCheckDto.SAME;
        }
        return new AddressCheckDto(AddressDifference.NUMBER, numberOnMap,
                address.with(written.getFirst(), numberOnMap));
    }

    private boolean isInside(JsonNode place, double latitude, double longitude) {
        JsonNode box = place.path("boundingbox");
        try {
            return box.size() == 4
                    && isBetween(box.get(0), latitude, box.get(1))
                    && isBetween(box.get(2), longitude, box.get(3));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isBetween(JsonNode low, double value, JsonNode high) {
        return Double.parseDouble(low.asString("")) <= value && value <= Double.parseDouble(high.asString(""));
    }
}
