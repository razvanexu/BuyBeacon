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
            "ciocol, ciocolata, SAME_START", "cabinet, cabine, SIMILAR", "ou, ora, NONE", "mere, miere, NONE"})
    void comparesWords(String word, String categoryWord, WordMatch expected) {
        assertThat(WordMatch.between(word, categoryWord)).isEqualTo(expected);
    }
}
