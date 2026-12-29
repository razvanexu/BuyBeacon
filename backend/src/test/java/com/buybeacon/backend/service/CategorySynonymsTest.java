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

    @Test
    void somePhrasesMustStayTogether() {
        assertThat(synonyms.apply(List.of("nivea", "lapte", "corp"))).containsExactly("lotiuni", "creme", "hidratante", "nivea");
        assertThat(synonyms.apply(List.of("sapun", "lapte", "miere", "corp")))
                .containsExactly("sapun", "lapte", "miere", "corp");
        assertThat(synonyms.apply(List.of("lapte"))).containsExactly("lapte");
    }

    @Test
    void aProductIsNotRenamedAfterItsIngredients() {
        assertThat(synonyms.applyToProduct(List.of("pizza", "mozzarella"))).containsExactly("pizza", "mozzarella");
        assertThat(synonyms.applyToProduct(List.of("125g", "mozzarella"))).containsExactly("branza", "125g");
        assertThat(synonyms.applyToProduct(List.of("lapte", "corp", "migdale")))
                .containsExactly("lotiuni", "creme", "hidratante", "migdale");
        assertThat(synonyms.applyToProduct(List.of("lapte", "alpro", "migdale")))
                .containsExactly("lapte", "vegetal", "alpro");
    }
}
