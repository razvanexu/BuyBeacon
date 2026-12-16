package com.buybeacon.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CategorySynonymsTest {

    private final CategorySynonyms synonyms = new CategorySynonyms();

    @Test
    void replacesAPhraseAndKeepsTheOtherWords() {
        assertThat(synonyms.apply(List.of("cascaval", "afumat"))).containsExactly("branza", "afumat");
        assertThat(synonyms.apply(List.of("mancare", "umeda", "pisica"))).containsExactly("hrana", "pisici", "umeda");
    }

    @Test
    void usesTheLongestPhrase() {
        assertThat(synonyms.apply(List.of("ton", "conserva"))).containsExactly("conserve", "fructe", "mare");
    }

    @Test
    void wholeQuerySynonymsLeaveLongerQueriesAlone() {
        assertThat(synonyms.apply(List.of("ulei"))).containsExactly("ulei", "vegetal");
        assertThat(synonyms.apply(List.of("ulei", "motor"))).containsExactly("ulei", "motor");
    }

    @Test
    void leavesUnknownWordsAlone() {
        assertThat(synonyms.apply(List.of("lapte"))).containsExactly("lapte");
    }
}
