package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.dto.AddressPlaceDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AddressFinderTest {

    private static final long ACCOUNT = 7;
    private static final String STREET_ONLY = """
            [{"lat":"45.7","lon":"21.2","address":{"road":"DN1","village":"Izvin"}}]""";

    private final NominatimClient openStreetMap = mock();
    private final GooglePlacesClient google = mock();
    private final PlacesUsageService usage = mock();
    private final AddressFinder finder = new AddressFinder(openStreetMap, google,
            new CompanyGoogleLimiter(usage, Clock.systemUTC()));

    @Test
    void anExactAddressOnOpenStreetMapIsEnough() {
        onOpenStreetMap("""
                [{"lat":"45.7561","lon":"21.226","address":{"house_number":"4a","road":"Strada Mărășești",
                  "city":"Timișoara"}}]""");

        assertThat(finder.find(ACCOUNT, "Strada Mărășești 4A, Timișoara"))
                .isEqualTo(new AddressPlaceDto(45.7561, 21.226, true, "Timișoara"));
        verifyNoInteractions(google, usage);
    }

    @Test
    void onlyWhatTheMapKnowsIsSearchedThere() {
        onOpenStreetMap("""
                [{"lat":"44.43","lon":"26.09","address":{"house_number":"49-53","city":"București"}}]""");

        assertThat(finder.find(ACCOUNT, "Calea Victoriei nr. 49, parter, București").exact()).isTrue();
        verify(openStreetMap).findAddress("Calea Victoriei 49, București");
        verifyNoInteractions(google, usage);
    }

    @Test
    void googleIsAskedWithTheWholeAddressWhenTheNumberIsMissing() {
        onOpenStreetMap(STREET_ONLY);
        onGoogle("DN1 nr 33, Izvin", new Place("a", "DN1 33", 45.8, 21.4), new Place("b", "DN1 34", 45.9, 21.5));

        assertThat(finder.find(ACCOUNT, "DN1 nr 33, Izvin")).isEqualTo(new AddressPlaceDto(45.8, 21.4, false, null));
    }

    @Test
    void aBuildingWithAnotherNumberIsNotExact() {
        onOpenStreetMap("""
                [{"lat":"45.7","lon":"21.2","address":{"house_number":"12","city":"Arad"}}]""");

        assertThat(finder.find(ACCOUNT, "Strada Lungă, Arad")).isEqualTo(new AddressPlaceDto(45.7, 21.2, false, null));
    }

    @Test
    void theStreetOnOpenStreetMapIsUsedWhenGoogleCannotHelp() {
        AddressPlaceDto street = new AddressPlaceDto(45.7, 21.2, false, null);
        onOpenStreetMap(STREET_ONLY);

        assertThat(finder.find(ACCOUNT, "DN1 33, Izvin")).isEqualTo(street);
        verifyNoInteractions(google);

        when(usage.tryUse()).thenReturn(true);
        assertThat(finder.find(ACCOUNT, "DN1 33, Izvin")).isEqualTo(street);

        when(google.searchByName(anyString(), anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenThrow(new ResourceAccessException("timeout"));
        assertThat(finder.find(ACCOUNT, "DN1 33, Izvin")).isEqualTo(street);
    }

    @Test
    void openStreetMapIsStillSearchedAfterTheLastGoogleSearchOfTheDay() {
        onOpenStreetMap(STREET_ONLY);
        onGoogle("DN1 33, Izvin", new Place("a", "DN1 33", 45.8, 21.4));
        for (int i = 0; i < CompanyGoogleLimiter.MAX_PER_DAY; i++) {
            assertThat(finder.find(ACCOUNT, "DN1 33, Izvin").latitude()).isEqualTo(45.8);
        }

        assertThat(finder.find(ACCOUNT, "DN1 33, Izvin").latitude()).isEqualTo(45.7);
        assertThat(finder.find(ACCOUNT + 1, "DN1 33, Izvin").latitude()).isEqualTo(45.8);
    }

    @Test
    void googleIsAskedWhenOpenStreetMapFails() {
        when(openStreetMap.findAddress(anyString())).thenThrow(new ResourceAccessException("timeout"));
        onGoogle("DN1 33, Izvin", new Place("a", "DN1 33", 45.8, 21.4));

        assertThat(finder.find(ACCOUNT, "DN1 33, Izvin")).isEqualTo(new AddressPlaceDto(45.8, 21.4, false, null));
    }

    @Test
    void anAddressFoundNowhereIsReported() {
        onOpenStreetMap("[]");
        when(usage.tryUse()).thenReturn(true);

        assertCode("Strada Inexistentă 1", ErrorCode.ADDRESS_NOT_FOUND);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "Strada\nLungă"})
    void anAddressIsRequired(String address) {
        assertCode(address, ErrorCode.MALFORMED_REQUEST);
        assertCode("a".repeat(256), ErrorCode.MALFORMED_REQUEST);
        verifyNoInteractions(openStreetMap, google, usage);
    }

    private void onOpenStreetMap(String answer) {
        when(openStreetMap.findAddress(anyString())).thenReturn(new ObjectMapper().readTree(answer));
    }

    private void onGoogle(String address, Place... places) {
        when(usage.tryUse()).thenReturn(true);
        when(google.searchByName(eq(address), anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(places));
    }

    private void assertCode(String address, ErrorCode code) {
        assertThatThrownBy(() -> finder.find(ACCOUNT, address)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
