package com.buybeacon.backend.service;

import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.dto.MapShopDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MapShopFinderTest {

    private final OpenStreetMapOverpassClient osm = mock();
    private final MapShopFinder finder = new MapShopFinder(osm, true);

    @Test
    void theClosestShopComesFirst() {
        answer("""
                {"type":"way","id":2,"center":{"lat":44.4278,"lon":26.1025},
                 "tags":{"name":"Farmacia Alfa","amenity":"pharmacy"}},
                {"type":"node","id":1,"lat":44.4269,"lon":26.1025,
                 "tags":{"name":"Mega Image","shop":"supermarket"}}
                """);

        assertThat(finder.findAround(44.4268, 26.1025, null)).containsExactly(
                new MapShopDto("osm:node:1", "Mega Image", 44.4269, 26.1025, 11),
                new MapShopDto("osm:way:2", "Farmacia Alfa", 44.4278, 26.1025, 111));
        verify(osm).execute("[out:json][timeout:10];(nwr(around:150,44.4268000,26.1025000)[shop];"
                + "nwr(around:150,44.4268000,26.1025000)[amenity=pharmacy];);out center tags;");
    }

    @Test
    void aCrowdedPlaceReturnsTheTwentyClosest() {
        answer(IntStream.rangeClosed(1, 25)
                .mapToObj(id -> """
                        {"type":"node","id":%d,"lat":%s,"lon":26,"tags":{"name":"Magazin %d","shop":"kiosk"}}
                        """.formatted(id, 44 + (26 - id) * 0.00001, id))
                .collect(Collectors.joining(",")));

        assertThat(finder.findAround(44., 26., null)).hasSize(20).first()
                .extracting(MapShopDto::shopId).isEqualTo("osm:node:25");
    }

    @Test
    void aShopWithTheSearchedNameIsFoundInACrowdedPlaceToo() {
        answer(IntStream.rangeClosed(1, 25)
                .mapToObj(id -> """
                        {"type":"node","id":%d,"lat":%s,"lon":26,"tags":{"name":"%s","shop":"kiosk"}}
                        """.formatted(id, 44 + id * 0.00001, id == 25 ? "Mega Image" : "Alfa " + id))
                .collect(Collectors.joining(",")));

        assertThat(finder.findSimilar("Mega Image Centru", 44, 26)).extracting(MapShopDto::shopId)
                .containsExactly("osm:node:25");
        assertThat(finder.findAround(44., 26., "Mega Image Centru")).hasSize(20).extracting(MapShopDto::shopId)
                .startsWith("osm:node:25", "osm:node:1", "osm:node:2");
    }

    @Test
    void aVerySmallCoordinateIsWrittenWithoutAnExponent() {
        answer("");

        assertThat(finder.findAround(0.00001, -0.00002, null)).isEmpty();
        verify(osm).execute("[out:json][timeout:10];(nwr(around:150,0.0000100,-0.0000200)[shop];"
                + "nwr(around:150,0.0000100,-0.0000200)[amenity=pharmacy];);out center tags;");
    }

    @ParameterizedTest
    @CsvSource({",26", "44,", "91,26", "44,-181", "NaN,26"})
    void aPlaceOutsideTheMapIsRefused(Double latitude, Double longitude) {
        assertCode(() -> finder.findAround(latitude, longitude, null), ErrorCode.MALFORMED_REQUEST);
        verifyNoInteractions(osm);
    }

    @Test
    void problemsWithTheMapAreReported() {
        when(osm.execute(anyString())).thenThrow(new ResourceAccessException("timeout")).thenReturn(null);

        assertCode(() -> finder.findAround(44., 26., null), ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        assertCode(() -> finder.findAround(44., 26., null), ErrorCode.SHOP_DETAILS_UNAVAILABLE);
        assertCode(() -> new MapShopFinder(osm, false).findAround(44., 26., null), ErrorCode.SHOP_DETAILS_UNAVAILABLE);
    }

    @Test
    void aLinkedShopHasToBeNearTheStore() {
        answer("""
                {"type":"way","id":2,"center":{"lat":44.4308,"lon":26.1025},
                 "tags":{"name":"Auchan","shop":"supermarket"}}
                """);

        assertThat(finder.isNear("osm:way:2", 44.4278, 26.1025)).isTrue();
        verify(osm).execute("[out:json][timeout:10];(way(2)(around:300,44.4278000,26.1025000)[shop];"
                + "way(2)(around:300,44.4278000,26.1025000)[amenity=pharmacy];);out center tags;");
        assertThat(finder.isNear("osm:node:2", 44.4278, 26.1025)).isFalse();

        answer("");
        assertThat(finder.isNear("osm:way:2", 44.4278, 26.1025)).isFalse();
    }

    @Test
    void aGooglePlaceIsNeverLinked() {
        assertThat(finder.isNear("place:ChIJpenny", 44.4278, 26.1025)).isFalse();
        verifyNoInteractions(osm);
    }

    @Test
    void aLinkIsNotAcceptedWithoutTheMap() {
        when(osm.execute(anyString())).thenThrow(new ResourceAccessException("timeout"));

        assertCode(() -> finder.isNear("osm:way:2", 44., 26.), ErrorCode.SHOP_DETAILS_UNAVAILABLE);
    }

    private void answer(String elements) {
        when(osm.execute(anyString())).thenReturn(new ObjectMapper().readTree("{\"elements\":[" + elements + "]}"));
    }

    private void assertCode(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
