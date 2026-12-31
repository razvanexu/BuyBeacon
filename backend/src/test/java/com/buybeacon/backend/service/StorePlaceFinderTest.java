package com.buybeacon.backend.service;

import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.dto.MapShopDto;
import com.buybeacon.backend.dto.StorePlaceDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StorePlaceFinderTest {

    private static final String ADDRESS = "Str. Lungă nr. 4, parter, Arad, 310012";
    private static final MapShopDto SHOP = new MapShopDto("osm:node:1", "Mega Image", 46.1801, 21.3101, 13);
    private static final MapShopDto SPORT = new MapShopDto("osm:node:2", "Mega Sport", 46.1802, 21.3101, 9);

    private final NominatimClient openStreetMap = mock();
    private final MapShopFinder shops = mock();
    private final StorePlaceFinder finder = new StorePlaceFinder(openStreetMap, shops);

    @Test
    void anExactAddressComesWithTheOnlyShopOfTheSameName() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"));
        when(shops.findSimilar(anyString(), anyDouble(), anyDouble())).thenReturn(List.of(SPORT, SHOP));
        assertThat(finder.find("Mega Image Centru", ADDRESS))
                .isEqualTo(new StorePlaceDto(46.18, 21.31, true, "osm:node:1", false));

        when(shops.findSimilar(anyString(), anyDouble(), anyDouble())).thenReturn(List.of());
        assertThat(finder.find("Farmacia Catena", ADDRESS))
                .isEqualTo(new StorePlaceDto(46.18, 21.31, true, null, false));
        verify(openStreetMap, times(2)).findAddress("Str. Lungă 4, Arad, 310012");
    }

    @Test
    void theCompanyChoosesAmongShopsThatCouldBeTheStore() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"));
        MapShopDto far = new MapShopDto("osm:node:3", "Mega Image", 46.181, 21.31, 111);
        for (List<MapShopDto> unclear : List.of(List.of(SPORT), List.of(SHOP, SHOP), List.of(far))) {
            when(shops.findSimilar("Mega Image", 46.18, 21.31)).thenReturn(unclear);

            assertThat(finder.find("Mega Image", ADDRESS))
                    .isEqualTo(new StorePlaceDto(46.18, 21.31, true, null, true));
        }
    }

    @Test
    void aStreetThatAlsoFitsButHasNoNumbersMakesTheAddressUnclear() {
        String house = place(46.18, 21.31, "Strada Lungă", "4", "Arad");
        onMap(house, place(46.25, 21.31, "Strada Lungă", "", "Arad"));
        assertThat(finder.find("Mega Image", ADDRESS).exact()).isTrue();

        onMap(house, place(46.25, 21.31, "Strada Lungă", "", "Arad").replace("{\"road\"", "{\"county\":\"Timiș\",\"road\""));
        assertThat(finder.find("Mega Image", ADDRESS).exact()).isFalse();

        onMap(place(46.18, 21.31, "Bulevardul Unirii", "4", "Iași"), place(46.25, 21.31, "Strada Unirii", "", "Iași"));
        assertThat(finder.find("Mega Image", "Unirii 4, Iași, 310012").exact()).isFalse();

        onMap(place(46.18, 21.31, "Bulevardul Unirii", "4", "Iași"), place(46.181, 21.31, "Strada Unirii", "4", "Iași"));
        assertThat(finder.find("Mega Image", "Unirii 4, Iași, 310012").exact()).isFalse();
    }

    @Test
    void thePostalCodeTellsApartStreetsWithTheSameName() {
        String first = place(44.43, 26.10, "Strada Lungă", "4", "București").replace("310012", "030011");
        String second = place(44.48, 26.02, "Strada Lungă", "4", "București").replace("310012", "010022");
        onMap(first, second);

        assertThat(finder.find("Mega Image", "Str. Lungă 4, București, 010022"))
                .isEqualTo(new StorePlaceDto(44.48, 26.02, true, null, false));
        assertThat(finder.find("Mega Image", "Str. Lungă 4, București, 030011").latitude()).isEqualTo(44.43);
        verify(openStreetMap, never()).findPostalCode(anyString());
    }

    @Test
    void anotherPostalCodeOnTheMapIsAcceptedOnlyNearTheWrittenOne() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"));
        String address = "Str. Lungă 4, Arad, 310099";
        String center = "[{\"lat\":\"%s\",\"lon\":\"21.31\",\"address\":{\"postcode\":\"%s\"}}]";

        when(openStreetMap.findPostalCode("310099")).thenReturn(json(center.formatted("46.188", "310099")));
        assertThat(finder.find("Mega Image", address).exact()).isTrue();

        for (String unclear : List.of(center.formatted("46.19", "310099"), center.formatted("46.18", "310098"), "[]")) {
            when(openStreetMap.findPostalCode("310099")).thenReturn(json(unclear));
            assertThat(finder.find("Mega Image", address).exact()).as(unclear).isFalse();
        }

        when(openStreetMap.findPostalCode("310099")).thenThrow(new ResourceAccessException("timeout"));
        assertFails(() -> finder.find("Mega Image", address), ErrorCode.MAP_UNAVAILABLE);
    }

    @Test
    void withoutAPostalCodeNoPlaceIsExact() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"));

        assertThat(finder.find("Mega Image", "Str. Lungă 4, Arad"))
                .isEqualTo(new StorePlaceDto(46.18, 21.31, false, null, false));
        verify(openStreetMap, never()).findPostalCode(anyString());
    }

    @Test
    void aPlaceThatOnlyLooksLikeTheAddressIsNotExact() {
        for (String other : List.of(
                place(46.18, 21.31, "Strada Lungă", "6", "Arad"),
                place(46.18, 21.31, "Strada Lungă", "", "Arad"),
                place(46.18, 21.31, "Strada Scurtă", "4", "Arad"),
                place(46.18, 21.31, "Strada Lungă", "4", "Timișoara"))) {
            onMap(other);
            assertThat(finder.find("Mega Image", ADDRESS)).as(other)
                    .isEqualTo(new StorePlaceDto(46.18, 21.31, false, null, false));
        }
        verifyNoInteractions(shops);
    }

    @Test
    void theSameAddressInTwoPlacesIsNotExact() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"), place(46.25, 21.31, "Strada Lungă", "4", "Arad"));

        assertThat(finder.find("Mega Image", ADDRESS).exact()).isFalse();
    }

    @Test
    void theSameBuildingFoundTwiceIsExact() {
        onMap(place(46.181, 21.31, "Strada Lungă", "", "Arad"), place(46.18, 21.31, "Strada Lungă", "4", "Arad"),
                place(46.1801, 21.31, "Strada Lungă", "4", "Arad"));

        assertThat(finder.find("Mega Image", ADDRESS)).isEqualTo(new StorePlaceDto(46.18, 21.31, true, null, false));
    }

    @Test
    void whatTheMapCannotAnswerIsNotTakenAsNotFound() {
        onMap();
        assertFails(() -> finder.find("Mega Image", ADDRESS), ErrorCode.ADDRESS_NOT_FOUND);

        when(openStreetMap.findAddress(anyString())).thenThrow(new ResourceAccessException("timeout"));
        assertFails(() -> finder.find("Mega Image", ADDRESS), ErrorCode.MAP_UNAVAILABLE);
    }

    @Test
    void shopsThatCannotBeReadStopTheSearch() {
        onMap(place(46.18, 21.31, "Strada Lungă", "4", "Arad"));
        when(shops.findSimilar(anyString(), anyDouble(), anyDouble())).thenThrow(new ApiException(ErrorCode.SHOP_DETAILS_UNAVAILABLE));

        assertFails(() -> finder.find("Mega Image", ADDRESS), ErrorCode.MAP_UNAVAILABLE);
    }

    @Test
    void theNameAndTheAddressAreRequired() {
        assertFails(() -> finder.find(" ", ADDRESS), ErrorCode.MALFORMED_REQUEST);
        assertFails(() -> finder.find("Mega Image", null), ErrorCode.MALFORMED_REQUEST);
        assertFails(() -> finder.find("Mega Image", "a".repeat(256)), ErrorCode.MALFORMED_REQUEST);
        verifyNoInteractions(openStreetMap, shops);
    }

    private void onMap(String... places) {
        when(openStreetMap.findAddress(anyString())).thenReturn(json("[" + String.join(",", places) + "]"));
    }

    private JsonNode json(String text) {
        return new ObjectMapper().readTree(text);
    }

    private String place(double latitude, double longitude, String street, String number, String city) {
        return """
                {"lat":"%s","lon":"%s","address":{"road":"%s","house_number":"%s","city":"%s","postcode":"310012"}}"""
                .formatted(latitude, longitude, street, number, city);
    }

    private void assertFails(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
