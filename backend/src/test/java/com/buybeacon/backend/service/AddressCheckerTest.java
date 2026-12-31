package com.buybeacon.backend.service;

import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.dto.AddressCheckDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.AddressDifference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AddressCheckerTest {

    private static final double LATITUDE = 46.17;
    private static final double LONGITUDE = 21.31;

    private final NominatimClient openStreetMap = mock();
    private final AddressChecker checker = new AddressChecker(openStreetMap);

    @Test
    void anotherNumberIsOffered() {
        onMap("Arad", "Strada Lungă", "12");

        assertThat(check("Str. Lunga nr. 8 A, bl. 3, Arad")).isEqualTo(new AddressCheckDto(
                AddressDifference.NUMBER, "12", "Str. Lunga nr. 12, bl. 3, Arad"));
        assertThat(check("Str. Lunga nr. 12, Arad")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("Str. Lunga, Arad")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("Str. Lunga 8, 9, Arad")).isEqualTo(AddressCheckDto.SAME);
    }

    @Test
    void oneWordOfTheLocalityIsEnough() {
        onMap("Cluj-Napoca", "Strada General Magheru", "4");

        assertThat(check("Str. Magheru 4, Cluj")).isEqualTo(AddressCheckDto.SAME);
    }

    @Test
    void theNumberOfAnotherStreetIsNotOffered() {
        onMap("București", "Bulevardul Unirii", "10");

        assertThat(check("Piața Unirii 1, București")).isEqualTo(AddressCheckDto.SAME);
    }

    @Test
    void onlyTheBuildingUnderTheChosenPlaceIsCompared() {
        answer("""
                {"boundingbox":["46.1702","46.1704","21.309","21.311"],
                 "address":{"city":"Arad","road":"Strada Lungă","house_number":"12"}}""");
        assertThat(check("Strada Lungă 8, Arad")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("Strada Scurtă 12, Arad")).isEqualTo(AddressCheckDto.SAME);

        answer("""
                {"boundingbox":["46.169","46.171","21.309","21.311"],"address":{"city":"Arad","road":"Strada Lungă"}}""");
        assertThat(check("Strada Scurtă 12, Arad")).isEqualTo(AddressCheckDto.SAME);
    }

    @Test
    void aSquareIsAStreetToo() {
        answer("""
                {"boundingbox":["46.169","46.171","21.309","21.311"],
                 "address":{"city":"Arad","square":"Piața Mare","house_number":"2"}}""");

        assertThat(check("Piața Mare 1, Arad").corrected()).isEqualTo("Piața Mare 2, Arad");
    }

    @Test
    void aCommuneIsAcceptedWhenTheMapNamesOnlyTheVillage() {
        answer("""
                {"address":{"village":"Giarmata-Vii","county":"Timiș"}}""");

        assertThat(check("Str. Principală nr. 5, comuna Ghiroda, jud. Timiș")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("Str. Principală nr. 5, Ghiroda").difference()).isEqualTo(AddressDifference.LOCALITY);
    }

    @Test
    void anotherStreetOrLocalityIsReported() {
        onMap("Arad", "Strada Scurtă", "8");
        assertThat(check("Strada Lungă 8, Arad"))
                .isEqualTo(new AddressCheckDto(AddressDifference.STREET, "Strada Scurtă", null));

        onMap("Lugoj", "Strada Lungă", "8");
        assertThat(check("Strada Lungă 8, Arad"))
                .isEqualTo(new AddressCheckDto(AddressDifference.LOCALITY, "Lugoj", null));
    }

    @Test
    void theVillageOrItsMunicipalityIsEnough() {
        answer("""
                {"address":{"village":"Izvin","municipality":"Recaș"}}""");

        assertThat(check("DN6 12, Izvin")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("DN6 12, comuna Recas")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("DN6 12, Lugoj").onMap()).isEqualTo("Izvin");
    }

    @Test
    void nothingIsReportedWhenTheMapDoesNotKnowThePlace() {
        answer("{\"error\":\"Unable to geocode\"}");
        assertThat(check("Strada Lungă 8, Arad")).isEqualTo(AddressCheckDto.SAME);

        when(openStreetMap.addressAt(LATITUDE, LONGITUDE)).thenReturn(null)
                .thenThrow(new ResourceAccessException("timeout"));
        assertThat(check("Strada Lungă 8, Arad")).isEqualTo(AddressCheckDto.SAME);
        assertThat(check("Strada Lungă 8, Arad")).isEqualTo(AddressCheckDto.SAME);
    }

    @ParameterizedTest
    @CsvSource({",46,21", "Arad,,21", "Arad,46,", "Arad,91,21"})
    void theAddressAndThePlaceAreRequired(String written, Double latitude, Double longitude) {
        assertThatThrownBy(() -> checker.check(written, latitude, longitude))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.MALFORMED_REQUEST));
        verifyNoInteractions(openStreetMap);
    }

    private AddressCheckDto check(String written) {
        return checker.check(written, LATITUDE, LONGITUDE);
    }

    private void onMap(String city, String street, String number) {
        answer("""
                {"boundingbox":["46.169","46.171","21.309","21.311"],
                 "address":{"city":"%s","road":"%s","house_number":"%s"}}"""
                .formatted(city, street, number));
    }

    private void answer(String place) {
        when(openStreetMap.addressAt(LATITUDE, LONGITUDE)).thenReturn(new ObjectMapper().readTree(place));
    }
}
