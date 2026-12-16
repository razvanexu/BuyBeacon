package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.model.PlacesSearchStatistics;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.service.PlacesStatisticsService;
import com.buybeacon.backend.service.TaxonomyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest
class PlacesStatisticsIntegrationTest {

    private static final PlacesSearchStatistics WITH_PLACES =
            new PlacesSearchStatistics(true, 1, 2, 3, 4, 5, 6, 700);

    @Autowired
    private PlacesStatisticsService placesStatisticsService;

    @Autowired
    private TaxonomyService taxonomyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM places_category_usage");
    }

    @Test
    void searchesOfOneDayAreAddedUp() {
        ShopTypes books = taxonomyService.resolveShopTypes("me");

        placesStatisticsService.record(books, PlacesSearchStatistics.osmOnly());
        placesStatisticsService.record(books, WITH_PLACES);
        placesStatisticsService.record(books, WITH_PLACES);

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM places_category_usage");
        assertThat(row.get("CATEGORY_ID")).isEqualTo("me");
        assertThat(row.get("USAGE_DATE")).hasToString(today().toString());
        assertThat(row.get("SEARCHES")).isEqualTo(3);
        assertThat(row.get("PLACES_SEARCHES")).isEqualTo(2);
        assertThat(row.get("TYPE_CALLS")).isEqualTo(2);
        assertThat(row.get("KEYWORD_CALLS")).isEqualTo(4);
        assertThat(row.get("TYPE_NEW_SHOPS")).isEqualTo(6);
        assertThat(row.get("KEYWORD_NEW_SHOPS")).isEqualTo(8);
        assertThat(row.get("BLOCKED_CALLS")).isEqualTo(10);
        assertThat(row.get("ERRORS")).isEqualTo(12);
        assertThat(row.get("PLACES_DURATION_MS")).isEqualTo(1400L);
    }

    @Test
    void everyDayHasItsOwnRow() {
        ShopTypes books = taxonomyService.resolveShopTypes("me");
        placesStatisticsService.record(books, WITH_PLACES);
        jdbcTemplate.update("UPDATE places_category_usage SET usage_date = ?", today().minusDays(1));

        placesStatisticsService.record(books, WITH_PLACES);

        assertThat(searches()).containsExactly(1, 1);
    }

    @Test
    void categoriesWithTheSameSearchShareTheFirstId() {
        placesStatisticsService.record(taxonomyService.resolveShopTypes("ap-2-3-3"), WITH_PLACES);
        placesStatisticsService.record(taxonomyService.resolveShopTypes("ap-2-2-1"), WITH_PLACES);

        assertThat(jdbcTemplate.queryForList("SELECT category_id FROM places_category_usage", String.class))
                .containsExactly("ap-2-2-1");
        assertThat(searches()).containsExactly(2);
    }

    @Test
    void simultaneousSearchesAreAllCounted() {
        ShopTypes books = taxonomyService.resolveShopTypes("me");

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            IntStream.range(0, 40)
                    .mapToObj(i -> CompletableFuture.runAsync(
                            () -> placesStatisticsService.record(books, WITH_PLACES), executor))
                    .toList()
                    .forEach(CompletableFuture::join);
        }

        assertThat(searches()).containsExactly(40);
    }

    @Test
    void unknownSearchIsIgnored() {
        ShopTypes unknown = new ShopTypes(true, List.of("shop=unknown"), List.of(), List.of());

        placesStatisticsService.record(unknown, WITH_PLACES);

        assertThat(searches()).isEmpty();
    }

    @Test
    void failedSaveDoesNotReachTheSearch() {
        ShopTypes books = taxonomyService.resolveShopTypes("me");
        jdbcTemplate.execute("ALTER TABLE places_category_usage RENAME TO places_category_usage_hidden");
        try {
            assertThatCode(() -> placesStatisticsService.record(books, WITH_PLACES)).doesNotThrowAnyException();
        } finally {
            jdbcTemplate.execute("ALTER TABLE places_category_usage_hidden RENAME TO places_category_usage");
        }
    }

    private List<Integer> searches() {
        return jdbcTemplate.queryForList("SELECT searches FROM places_category_usage", Integer.class);
    }

    private LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Bucharest"));
    }
}
