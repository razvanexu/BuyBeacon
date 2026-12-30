package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.service.PlacesUsageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PlacesUsageIntegrationTest {

    @Autowired
    private PlacesUsageService placesUsageService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM external_api_usage");
        set("places.enabled", "true");
        set("places.daily-cap", "150");
    }

    @Test
    void callsAreCountedUntilTheDailyCap() {
        set("places.daily-cap", "2");

        assertThat(placesUsageService.tryUse()).isTrue();
        assertThat(placesUsageService.tryUse()).isTrue();
        assertThat(placesUsageService.tryUse()).isFalse();

        assertThat(callsToday()).isEqualTo(2);
    }

    @Test
    void everyDayStartsFromZero() {
        set("places.daily-cap", "1");
        assertThat(placesUsageService.tryUse()).isTrue();
        assertThat(placesUsageService.tryUse()).isFalse();

        jdbcTemplate.update("UPDATE external_api_usage SET usage_date = ?", today().minusDays(1));

        assertThat(placesUsageService.tryUse()).isTrue();
        assertThat(callsToday()).isEqualTo(1);
    }

    @Test
    void nothingIsCountedWhenPlacesIsOff() {
        set("places.enabled", "false");

        assertThat(placesUsageService.tryUse()).isFalse();

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM external_api_usage", Integer.class)).isZero();
    }

    @Test
    void theCapHoldsForSimultaneousCalls() {
        set("places.daily-cap", "10");

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<CompletableFuture<Boolean>> calls = IntStream.range(0, 40)
                    .mapToObj(i -> CompletableFuture.supplyAsync(placesUsageService::tryUse, executor))
                    .toList();

            assertThat(calls.stream().filter(CompletableFuture::join).count()).isEqualTo(10);
        }
        assertThat(callsToday()).isEqualTo(10);
    }

    private LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Bucharest"));
    }

    private int callsToday() {
        return jdbcTemplate.queryForObject(
                "SELECT calls FROM external_api_usage WHERE api = 'places' AND usage_date = ?", Integer.class, today());
    }

    private void set(String key, String value) {
        jdbcTemplate.update("UPDATE app_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }
}
