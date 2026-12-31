package com.buybeacon.backend.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AddressOnMapTest {

    private static final Map<String, String> COUNTIES = Map.of("Cluj-Napoca", "Cluj", "Piatra-Neamț", "Neamț",
            "Târgu Mureș", "Mureș", "Izvin", "Timiș", "Giroc", "Timiș", "Baia Mare", "Maramureș", "Iași", "Iași",
            "Timișoara", "Timiș", "Drobeta-Turnu Severin", "Mehedinți");
    private static final Map<String, String> COMMUNES = Map.of("Izvin", "Recaș", "Giroc", "Giroc");

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Str. Lungă nr. 4, Arad                       | Strada Lungă         | 4  | Arad                  | true",
            "LUNGA 4, ARAD                                | Strada Lungă         | 4  | Arad                  | true",
            "Str. Lungă nr. 4                             | Strada Lungă         | 4  | Arad                  | false",
            "Str. Lungă, Arad                             | Strada Lungă         | 4  | Arad                  | false",
            "Str. Lungă 4, Arad                           | Strada Lungă         | 5  | Arad                  | false",
            "Str. Lungă 4, Arad                           | Strada Scurtă        | 4  | Arad                  | false",
            "Str. Unirii 4, Iași                          | Bulevardul Unirii    | 4  | Iași                  | false",
            "Str. Lungă 4, Arad                           | Strada Lungă         | 4  | Timișoara             | false",
            "Bd. Eroilor 8, Cluj                          | Bulevardul Eroilor   | 8  | Cluj-Napoca           | false",
            "Str. Gării 2, Tg. Mureș                      | Strada Gării         | 2  | Târgu Mureș           | true",
            "Str. Gării 2, Tg. Jiu                        | Strada Gării         | 2  | Târgu Mureș           | false",
            "Str. Mare 4                                  | Strada Mare          | 4  | Baia Mare             | false",
            "Str. București 4, București                  | Strada București     | 4  | București             | true",
            "Str. București 4                             | Strada București     | 4  | București             | false",
            "Str. 1 Decembrie 1918 nr. 5, Arad            | Strada 1 Decembrie 1918 | 5 | Arad                | true",
            "Str. Republicii 10, jud. Cluj                | Strada Republicii    | 10 | Cluj-Napoca           | false",
            "Str. Republicii 10, Gherla, Cluj             | Strada Republicii    | 10 | Cluj-Napoca           | false",
            "Str. Lungă 4, Arad, jud. Arad                | Strada Lungă         | 4  | Arad                  | true",
            "Str. Lungă 4, com. Giroc, jud. Timiș         | Strada Lungă         | 4  | Giroc                 | false",
            "Str. Lungă 4, sat Izvin, com. Recaș, Timiș   | Strada Lungă         | 4  | Izvin                 | true",
            "Str. Lungă 4, sat Petrovaselo, com. Recaș    | Strada Lungă         | 4  | Izvin                 | false",
            "B-dul Gen. Ion Dragalina 4, bl. A3, parter, Arad, România | Bulevardul General Ion Dragalina | 4 | Arad | true",
            "Bd. Dragalina 4, Arad                        | Bulevardul General Ion Dragalina | 4 | Arad       | false",
            "Str. 1 Mai 9, Arad                           | Strada 9 Mai         | 1  | Arad                  | false",
            "Str. 9 Mai nr. 1, Arad                       | Strada 9 Mai         | 1  | Arad                  | true",
            "Str. 22 Decembrie 1989 nr. 4, Arad           | Strada 1 Decembrie 1918 | 4 | Arad                | false",
            "Str. I. Popescu 4, Arad                      | Strada Vasile Popescu | 4 | Arad                  | false",
            "Str. V. Popescu 4 A, Arad                    | Strada Vasile Popescu | 4A | Arad                 | true",
            "Str. Dr. Victor Babeș 4, Arad                | Strada Doctor Victor Babeș | 4 | Arad             | true",
            "Str. Al. I. Cuza 4, Arad                     | Strada Alexandru Ioan Cuza | 4 | Arad             | true",
            "Str. Prof. Ion Popescu 4, Arad               | Strada Profesor Ion Popescu | 4 | Arad            | true",
            "Str. Lungă 4, Roman, Arad                    | Strada Romanilor     | 4  | Arad                  | false",
            "Str. Unirii 4, Roman, Neamț                  | Strada Unirii        | 4  | Piatra-Neamț          | false",
            "Str. Lungă 4, lângă piață, Arad              | Strada Lungă         | 4  | Arad                  | false",
            "DN 1 nr. 33, Izvin                           | DN1                  | 33 | Izvin                 | true",
            "Bd. Eroilor 8, Cluj-Napoca, Cluj             | Bulevardul Eroilor   | 8  | Cluj-Napoca           | true",
            "Str. Lungă 4, Turnu Severin                  | Strada Lungă         | 4  | Drobeta-Turnu Severin | true",
            "Str. Unirii 10, Neamț                        | Strada Unirii        | 10 | Piatra-Neamț          | false",
            "Str. Mare 4, Arad                            | Strada Ștefan cel Mare | 4 | Arad                 | false",
            "Str. Ștefan cel Mare 4, Arad                 | Strada Ștefan cel Mare | 4 | Arad                 | true",
            "Str. Lungă 4, Arad                           | Strada Valea Lungă   | 4  | Arad                  | false",
            "Str. Dan Popescu 4, Arad                     | Strada Dorian Popescu | 4 | Arad                  | false",
            "Str. Ion Popescu 4, Arad                     | Strada Ionel Popescu | 4  | Arad                  | false",
            "Str. Unirii 4, Arad                          | Strada Piața Unirii  | 4  | Arad                  | false",
            "Bd. Mihai Viteazu 4, Arad                    | Bulevardul Mihai Viteazul | 4 | Arad              | true",
            "Str. Lungă 4, sat Izvin, com. Giroc, Timiș   | Strada Lungă         | 4  | Izvin                 | false",
            "Str. Lungă 4, sat Izvin, jud. Arad           | Strada Lungă         | 4  | Izvin                 | false",
            "Str. Lungă 4 satul Izvin comuna Recaș județul Timiș | Strada Lungă  | 4  | Izvin                 | true",
            "Str. Lungă 4, jud. Timiș orașul Timișoara    | Strada Lungă         | 4  | Timișoara             | true",
            "Str. Lungă 4, Arad, jud. Arad 310012         | Strada Lungă         | 4  | Arad                  | true",
            "Str. Lungă 4, Arad, jud. Arad cod poștal 310012 | Strada Lungă      | 4  | Arad                  | true",
            "Sat Izvin, str. Lungă, com. Recaș nr. 4, jud. Timiș | Strada Lungă  | 4  | Izvin                 | true",
            "Bd. România 4, Arad, România                 | Bulevardul România   | 4  | Arad                  | true",
            "Str. Lungă 4, Arad, România, 310012          | Strada Lungă         | 4  | Arad                  | true",
            "Arad, str. Lungă nr. 4, 310012               | Strada Lungă         | 4  | Arad                  | true"})
    void anExactPlaceHasTheWholeStreetTheNumberAndTheLocality(
            String written, String street, String number, String locality, boolean exact) {
        WrittenAddress address = new WrittenAddress(written);
        AddressOnMap place = AddressOnMap.from(new ObjectMapper().valueToTree(Map.of("road", street,
                "house_number", number, "city", locality, "county", COUNTIES.getOrDefault(locality, "Arad"),
                "municipality", COMMUNES.getOrDefault(locality, ""))));

        assertThat(place.fits(address) && place.hasNumberOf(address)).isEqualTo(exact);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Str. Principală 12, Unirea | true", "Str. Principală 12, com. Unirea, jud. Alba | false",
            "Str. Principală 12, Unirea, jud. Alba | true", "Str. Principală 12, Unirea, Alba | true",
            "Str. Principală 12, Unirea, Dolj | false"})
    void theCountyMayBeLeftOutButNotWrong(String written, boolean fits) {
        for (String kind : List.of("village", "town")) {
            AddressOnMap place = AddressOnMap.from(new ObjectMapper().valueToTree(Map.of("road", "Strada Principală",
                    "house_number", "12", kind, "Unirea", "municipality", "Unirea", "county", "Alba")));

            assertThat(place.fits(new WrittenAddress(written))).as(kind).isEqualTo(fits);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Str. Lungă 4, Hărman, jud. Brașov | Hărman | false",
            "Str. Lungă 4, sat Podu Oltului, com. Hărman, jud. Brașov | Hărman | true",
            "Str. Lungă 4, Podu Oltului, Hărman, Brașov | Hărman | true",
            "Str. Lungă 4, sat Podu Oltului, com. Florești, jud. Brașov | Hărman | false",
            "Str. Lungă 4, sat Podu Oltului, com. Hărman, jud. Brașov | Zona Metropolitană Brașov | true",
            "Str. Lungă 4, sat Podu Oltului, com. Hărman | Zona Metropolitană Brașov | true"})
    void theVillageMattersNotOnlyItsCommune(String written, String commune, boolean fits) {
        for (String kind : commune.startsWith("Zona") ? List.of("municipality") : List.of("municipality", "city")) {
            AddressOnMap place = AddressOnMap.from(new ObjectMapper().valueToTree(Map.of("road", "Strada Lungă",
                    "house_number", "4", "village", "Podu Oltului", kind, commune, "county", "Brașov")));

            assertThat(place.fits(new WrittenAddress(written))).as(kind).isEqualTo(fits);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Str. Lungă 4, București, sector 6 | true", "Str. Lungă 4, sect. 2, București | false",
            "Str. Lungă 4, București | true", "Str. Lungă 4, Militari, București | true"})
    void theSectorHasToBeTheSame(String written, boolean fits) {
        AddressOnMap place = AddressOnMap.from(new ObjectMapper().valueToTree(Map.of("road", "Strada Lungă",
                "house_number", "4", "city", "București", "district", "Sector 6", "suburb", "Militari")));

        assertThat(place.fits(new WrittenAddress(written))).isEqualTo(fits);
    }
}
