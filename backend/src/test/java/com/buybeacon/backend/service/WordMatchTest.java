package com.buybeacon.backend.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class WordMatchTest {

    @ParameterizedTest
    @CsvSource({
            "lapte, lapte, SAME_WORD", "papusa, papusi, SAME_STEM", "caiet, caiete, SAME_STEM",
            "iaurturi, iaurt, SAME_STEM", "castravetii, castraveti, SAME_STEM", "prosop, prosoape, SAME_STEM",
            "incarcator, incarcatoare, SAME_STEM", "suc, sucuri, SAME_STEM", "tricou, tricouri, SAME_STEM", "unt, untura, SAME_START",
            "ciocol, ciocolata, SAME_START", "cabinet, cabine, SIMILAR", "oreo, orez, NONE", "mar, mare, NONE", "cana, canal, SAME_START", "cablul, cablu, SAME_STEM",
            "coca, coc, NONE", "cola, coli, NONE", "mar, mari, NONE", "cola, coala, NONE", "ceapa, cepe, SAME_STEM", "mar, mere, SAME_STEM", "paste, pastile, NONE", "carte, cartele, NONE", "cartele, carti, NONE", "cartela, cartele, SAME_STEM", "carte, carti, SAME_STEM", "tigai, tigari, NONE", "lama, lamai, NONE", "lamaie, lamai, SAME_STEM", "ou, oua, SAME_STEM", "bec, becuri, SAME_STEM", "fir, fire, SAME_STEM", "vas, vase, SAME_STEM", "vin, vinul, SAME_STEM",
            "oua, ouale, SAME_STEM", "dorna, dornuri, SIMILAR", "borsec, borsete, SIMILAR", "ou, ora, NONE", "mere, miere, NONE"})
    void comparesWords(String word, String categoryWord, WordMatch expected) {
        assertThat(WordMatch.between(word, categoryWord)).isEqualTo(expected);
    }
}
