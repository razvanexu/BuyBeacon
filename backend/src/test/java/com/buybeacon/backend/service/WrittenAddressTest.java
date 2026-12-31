package com.buybeacon.backend.service;

import com.buybeacon.backend.service.WrittenAddress.StreetMatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class WrittenAddressTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Str. Mărășești nr. 4, Timișoara                  | Str. Mărășești 4, Timișoara",
            "DN1 NR 33, sat Izvin, comuna Recaș, județul Timiș | DN1 33, Izvin, Recaș, Timiș",
            "DN 1 nr. 33, Izvin                               | DN1 33, Izvin",
            "Strada Comunei 5, Satu Mare, jud. Satu Mare      | Strada Comunei 5, Satu Mare, Satu Mare",
            "Bd. Iuliu Maniu 71, bl. 3, sc. B, et. 1, ap. 14, București | Bd. Iuliu Maniu 71, București",
            "Calea Victoriei 49, parter, sector 1, București  | Calea Victoriei 49, București",
            "Strada Lungă 8 A, bloc A3, scara 2, Arad         | Strada Lungă 8A, Arad",
            "Strada Lungă 10 - 12, Arad, cod poștal 310012    | Strada Lungă 10-12, Arad",
            "Bd. Eroilor 8, municipiul Cluj-Napoca, județ Cluj | Bd. Eroilor 8, Cluj-Napoca, Cluj",
            "Str. Lungă 39, oraș Recaș, loc. Izvin            | Str. Lungă 39, Recaș, Izvin",
            "Strada Lungă nr. 8, bl. 10 A, sc. 1, Arad        | Strada Lungă 8, Arad",
            "Strada Lungă 8, bl. A 12, bl. M3-M4, Arad        | Strada Lungă 8, Arad",
            "Piața Trandafirilor 10, Tg. Mureș                | Piața Trandafirilor 10, Târgu Mureș",
            "Calea lui Traian 100, mun. Rm.Vâlcea             | Calea lui Traian 100, Râmnicu Vâlcea",
            "Bd. România 10, Arad, România                    | Bd. România 10, Arad",
            "Str. Lungă nr. 8/A, Arad                         | Str. Lungă 8A, Arad",
            "Str. Lungă nr. 8, Arad, 310012                   | Str. Lungă 8, Arad, 310012",
            "Str. Lungă 8, Arad, România, 310012              | Str. Lungă 8, Arad, 310012",
            "Str. Lungă 8, Arad, România 310012               | Str. Lungă 8, Arad 310012",
            "Str. Lungă 8, Arad, ROMÂNIA.                     | Str. Lungă 8, Arad"})
    void onlyWhatTheMapKnowsIsSearched(String written, String searched) {
        assertThat(new WrittenAddress(written).forMapSearch()).isEqualTo(searched);
    }

    @Test
    void thePostalCodeIsTheLastGroupOfSixDigits() {
        assertThat(new WrittenAddress("Str. Lungă 8, 310011 Arad, 310012").postalCode()).contains("310012");
        assertThat(new WrittenAddress("Str. Lungă 8, Arad, 31001, tel. 0257000000").postalCode()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Strada Lungă 8, Arad                       | 8",
            "Str. Lungă nr. 8 A, Arad                   | 8 A",
            "Strada Lungă bloc 3, nr. 8, Arad           | 8",
            "București, sect. 1, Calea Victoriei 10     | 10",
            "Str. 1 Decembrie 1918 nr 5, Arad           | 5",
            "Strada Lungă 10 - 12, Arad                 | 10 - 12",
            "Str. Lungă nr. 8/A, Arad                   | 8/A",
            "Strada Lungă 8 bis, Arad                   | 8 bis",
            "Strada Lungă nr. 8 - Arad                  | 8",
            "8 B-dul Eroilor, Arad                      | 8",
            "DN 1 nr. 33, Arad                          | 33",
            "DN-6 33, Arad                              | 33",
            "Strada Lungă 8 bl. A3 sc. B et. 2 ap. 14   | 8"})
    void theStreetNumberIsRead(String written, String number) {
        assertThat(new WrittenAddress(written).numbers("")).extracting(WrittenAddress.Number::value)
                .containsExactly(number);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Strada Lungă, Arad", "Strada Lungă bl. 3 ap. 2, Arad", "Strada Lungă bl. A 12, Arad", "DN1 km 17+900, Arad",
            "Strada 1 Decembrie 1918, Arad", "Arad 310012"})
    void anAddressWithoutAStreetNumberHasNone(String written) {
        assertThat(new WrittenAddress(written).numbers("Strada 1 Decembrie 1918")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"8, 8, true", "8 A, 8a, true", "8/A, 8A, true", "8-a, 8 A, true", "8 bis, 8bis, true",
            "8/A, 12, false", "3/5, 5, true", "49, 49-53, true", "51, 49-53, true", "10-12, 12, true",
            "10 - 12, 10-12, true", "8, 8A, false", "8, 18, false", "55, 49-53, false", "8, '', false"})
    void numbersAreComparedWithTheirRanges(String one, String other, boolean isSame) {
        assertThat(WrittenAddress.isSameNumber(one, other)).isEqualTo(isSame);
        assertThat(WrittenAddress.isSameNumber(other, one)).isEqualTo(isSame);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Str. Mihai Viteazul 8, Arad      | Strada Mihai Viteazu                  | SAME",
            "Calea Dorobanți 8, București     | Calea Dorobanților                    | SAME",
            "Bd. Mihai I 1, Timisoara         | Bulevardul Regele Mihai I             | SAME",
            "Bd. Ștefan cel Mare 8, Iași      | Bulevardul Ștefan cel Mare și Sfânt   | SAME",
            "B-dul Revoluției 8, Timișoara    | Bulevardul Revoluției din 1989        | SAME",
            "Str. Magheru 4, Cluj             | Strada General Magheru                | SAME",
            "Strada Lungă 8, Arad             | Strada Scurtă                         | ANOTHER",
            "Strada Mare 8, Arad              | Strada Mărășești                      | ANOTHER",
            "Str. General Eremia 8, Arad      | Strada General Magheru                | ANOTHER",
            "Str. Primăriei 8, Arad           | Strada Primăverii                     | ANOTHER",
            "Str. Mihai Viteazu 8, Arad       | Strada Mihai Eminescu                 | UNKNOWN",
            "Piața Unirii 1, București        | Bulevardul Unirii                     | UNKNOWN",
            "Eroilor 8, Arad                  | Strada Scurtă                         | UNKNOWN",
            "Sat Izvin nr. 120, com. Recaș    | Strada Principală                     | UNKNOWN",
            "Strada 22 nr. 8, Arad            | Strada 22                             | UNKNOWN",
            "DN 1 nr. 33, Arad                | Strada Morii                          | UNKNOWN",
            "Strada Lungă 8, Arad             | DN7                                   | UNKNOWN",
            "Strada Lungă 8, Arad             | ''                                    | UNKNOWN"})
    void streetsAreTheSameOrOthersOnlyWhenItIsClear(String written, String onMap, StreetMatch match) {
        assertThat(new WrittenAddress(written).compareStreet(onMap)).isEqualTo(match);
    }

    @Test
    void onlyTheNumberIsReplaced() {
        WrittenAddress address = new WrittenAddress("Strada Lungă bloc 8, nr. 8 A, ap. 8, Arad");

        assertThat(address.with(address.numbers("Strada Lungă").getFirst(), "12"))
                .isEqualTo("Strada Lungă bloc 8, nr. 12, ap. 8, Arad");
    }
}
