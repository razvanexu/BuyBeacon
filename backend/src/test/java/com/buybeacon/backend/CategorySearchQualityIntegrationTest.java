package com.buybeacon.backend;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.service.CategorySearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

    @Autowired
    private CategorySearchService categorySearchService;

    @Test
    void realProductsGetTheRightCategoryFirst() throws IOException {
        assertThat(missedProducts(1)).hasSizeLessThanOrEqualTo(MAX_MISSED_FIRST);
    }

    @Test
    void realProductsGetTheRightCategoryInTheFirstThree() throws IOException {
        assertThat(missedProducts(3)).hasSizeLessThanOrEqualTo(MAX_MISSED_TOP_THREE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "cabinet veterinar", "asigurare auto", "abonament metrou", "programare dentist", "benzina", "coafor",
            "medic stomatolog"})
    void servicesGetNoSuggestions(String query) {
        assertThat(categorySearchService.search(query)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.5", "500"})
    void numbersAloneGetNoSuggestions(String query) {
        assertThat(categorySearchService.search(query)).isEmpty();
    }

    private List<String> missedProducts(int places) throws IOException {
        return new ClassPathResource("category_search_products.csv").getContentAsString(StandardCharsets.UTF_8)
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
