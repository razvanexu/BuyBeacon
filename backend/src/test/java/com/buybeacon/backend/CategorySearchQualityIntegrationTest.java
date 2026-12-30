package com.buybeacon.backend;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.service.CategorySearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CategorySearchQualityIntegrationTest {

    private static final int MAX_MISSED_FIRST = 11;
    private static final int MAX_MISSED_TOP_THREE = 4;
    private static final int MAX_MISSED_STORE_NAMES = 1;
    private static final String SHORT_NAMES = "category_search_products.csv";
    private static final String STORE_NAMES = "category_search_store_products.csv";

    @Autowired
    private CategorySearchService categorySearchService;

    @Test
    void realProductsGetTheRightCategoryFirst() throws IOException {
        assertThat(missedProducts(SHORT_NAMES, 1)).hasSizeLessThanOrEqualTo(MAX_MISSED_FIRST);
    }

    @Test
    void realProductsGetTheRightCategoryInTheFirstThree() throws IOException {
        assertThat(missedProducts(SHORT_NAMES, 3)).hasSizeLessThanOrEqualTo(MAX_MISSED_TOP_THREE);
    }

    @Test
    void fullStoreNamesGetTheRightCategoryFirst() throws IOException {
        assertThat(missedProducts(STORE_NAMES, 1)).hasSizeLessThanOrEqualTo(MAX_MISSED_STORE_NAMES);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "cabinet veterinar", "asigurare auto", "abonament metrou", "programare dentist", "benzina", "coafor",
            "medic stomatolog", "programare cabinet veterinar", "abonament lunar metrou bucuresti"})
    void servicesGetNoSuggestions(String query) {
        assertThat(categorySearchService.search(query)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.5", "500"})
    void numbersAloneGetNoSuggestions(String query) {
        assertThat(categorySearchService.search(query)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"Comutator de nivel 2,el-12-3-2", "Comutator de nivel 3,el-12-3-3",
            "Comutator de nivel 3 Cisco Catalyst,el-12-3-3", "Baterie pentru player MP3,el-7-15-1-7",
            "Imprimanta 3D Creality,el-13-2"})
    void numbersInTheNameChooseTheCategory(String product, String categoryId) {
        assertThat(categorySearchService.search(product).getFirst().id()).isEqualTo(categoryId);
        assertThat(categorySearchService.findBestCategories(List.of(product))).containsEntry(product, categoryId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Comutator de nivel", "Comutator de nivel 4 Cisco"})
    void aCategoryWithAnotherNumberIsNotChosenForAStoreProduct(String product) {
        assertThat(categorySearchService.search(product)).isNotEmpty();
        assertThat(categorySearchService.findBestCategories(List.of(product)))
                .doesNotContainValue("el-12-3-2").doesNotContainValue("el-12-3-3");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hrană pentru pisici", " hrana  pentru\u00a0PISICI\u00a0"})
    void anExactCategoryNameIsFoundWhateverItsSpaces(String name) {
        assertThat(categorySearchService.findCategoriesByName(List.of(name))).containsEntry(name, "ap-2-2-1");
        assertThat(categorySearchService.findCategoriesByIdOrName(List.of(name))).containsEntry(name, List.of("ap-2-2-1"));
    }

    @ParameterizedTest
    @CsvSource({"Baterie pentru player MP4,el-7-15-1-7", "Telefon cu fir Panasonic,el-4-8-3",
            "Bere Ursus cu alcool,fb-1-8-1", "Hrana uscata pisici Whiskas,ap-2-2-1-1"})
    void aCategoryWithAnotherQualifierIsNotChosenForAStoreProduct(String product, String wrongCategoryId) {
        assertThat(categorySearchService.findBestCategories(List.of(product))).doesNotContainValue(wrongCategoryId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Coca-Cola 2L", "Borsec 2L", "Dorna 2L", "Whiskas pui 1.4kg"})
    void aBrandAloneGetsNoCategory(String product) {
        assertThat(categorySearchService.findBestCategories(List.of(product))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"Odorizant apa toaleta,hg-3-40", "Sapun lichid cu lapte si miere pentru corp,hb-3-2-1"})
    void wordsOfACompoundNameCountOnlyTogether(String product, String categoryId) {
        assertThat(categorySearchService.search(product).getFirst().id()).startsWith(categoryId);
    }

    @ParameterizedTest
    @CsvSource({"Suc de portocale 1L,fb-1-7", "500ml Lapte Zuzu,fb-1-9", "Ulei,fb-2-5-12", "Paste,fb-2-14"})
    void theMainWordChoosesTheCategoryOfAProduct(String product, String categoryId) {
        assertThat(categorySearchService.findBestCategories(List.of(product)).get(product)).startsWith(categoryId);
    }

    @Test
    void aVeryLongQueryGetsNoSuggestions() {
        assertThat(categorySearchService.search("fara a" + ",".repeat(100_000))).isEmpty();
    }

    @Test
    void theOppositeCategoryIsNotSuggested() {
        assertThat(categorySearchService.search("telefon cu fir")).extracting(CategorySuggestionDto::id)
                .contains("el-4-8-2").doesNotContain("el-4-8-3");
        assertThat(categorySearchService.search("bere fara alcool").getFirst().id()).isEqualTo("fb-1-8-1");
    }

    private List<String> missedProducts(String file, int places) throws IOException {
        return new ClassPathResource(file).getContentAsString(StandardCharsets.UTF_8)
                .lines()
                .skip(1)
                .map(line -> line.split(";", -1))
                .filter(fields -> !fields[1].isEmpty())
                .filter(fields -> categorySearchService.search(fields[0]).stream()
                        .limit(places)
                        .map(CategorySuggestionDto::id)
                        .noneMatch(id -> isAccepted(id, fields[1])))
                .map(fields -> fields[0])
                .toList();
    }

    private boolean isAccepted(String id, String accepted) {
        return Arrays.stream(accepted.split(" "))
                .anyMatch(category -> id.equals(category) || id.startsWith(category + "-"));
    }
}
