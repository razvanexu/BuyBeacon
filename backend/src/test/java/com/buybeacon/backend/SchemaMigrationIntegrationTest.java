package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.service.WebSearchService;
import com.buybeacon.backend.repository.AccountCodeRepository;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class SchemaMigrationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AccountCodeRepository accountCodes;

    @Value("${spring.jpa.hibernate.ddl-auto}")
    private String ddlAuto;

    @MockitoBean
    private WebSearchService webSearchService;

    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void allMigrationsAreApplied() {
        assertThat(Arrays.stream(flyway.info().applied()).map(MigrationInfo::getVersion).map(Object::toString))
                .contains("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17",
                        "18", "19");
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void hibernateOnlyValidatesTheSchema() {
        assertThat(ddlAuto).isEqualTo("validate");
    }

    @Test
    void productLimitsHaveDefaultValues() {
        assertThat(setting("guest.max-products")).isEqualTo("3");
        assertThat(setting("user.max-products")).isEqualTo("50");
    }

    @Test
    void theNumberOfStoresOfACompanyIsNotASetting() {
        assertThat(jdbcTemplate.queryForList("SELECT setting_key FROM app_settings", String.class))
                .contains("stock.low-hours")
                .doesNotContain("company.max-stores");
    }

    @Test
    void lowStockExpiresAfterADayAndHighStockAfterAWeek() {
        assertThat(setting("stock.low-hours")).isEqualTo("24");
        assertThat(setting("stock.high-hours")).isEqualTo("168");
    }

    @Test
    void shopsFromOpenStreetMapAreKeptForSevenDaysByDefault() {
        assertThat(setting("osm.cache-days")).isEqualTo("7");
    }

    @Test
    void placesIsALimitedFallbackByDefault() {
        assertThat(setting("places.enabled")).isEqualTo("true");
        assertThat(setting("places.min-osm-shops")).isEqualTo("5");
        assertThat(setting("places.daily-cap")).isEqualTo("150");
    }

    @Test
    void accountEmailsAreDisabledByDefault() {
        assertThat(setting("account.emails-enabled")).isEqualTo("false");
    }

    @Test
    void emailRequestHistoryEnforcesMinuteAndRollingHour() {
        String key = "test-key";
        Instant start = Instant.parse("2026-12-22T09:00:00Z");
        assertThat(accountCodes.recordRequest(key, start)).isTrue();
        assertThat(accountCodes.recordRequest(key, start.plusSeconds(59))).isFalse();
        for (int i = 1; i < 5; i++) {
            assertThat(accountCodes.recordRequest(key, start.plusSeconds(60L * i))).isTrue();
        }
        assertThat(accountCodes.recordRequest(key, start.plusSeconds(3599))).isFalse();
        assertThat(accountCodes.recordRequest(key, start.plusSeconds(3600))).isTrue();
    }

    @Test
    void newAccountIsEnabledByDefault() {
        long userId = insertUser("ana@example.com", "USER");

        assertThat(jdbcTemplate.queryForObject("SELECT enabled FROM users WHERE id = ?", Boolean.class, userId))
                .isTrue();
    }

    @Test
    void newAccountStartsAtTokenVersionZero() {
        long userId = insertUser("ana@example.com", "USER");

        assertThat(jdbcTemplate.queryForObject("SELECT token_version FROM users WHERE id = ?", Integer.class, userId))
                .isZero();
    }

    @Test
    void emailIsUnique() {
        insertUser("ana@example.com", "USER");

        assertThatThrownBy(() -> insertUser("ana@example.com", "USER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void emailMustBeLowercase() {
        assertThatThrownBy(() -> insertUser("Ana@example.com", "USER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownRoleIsRejected() {
        assertThatThrownBy(() -> insertUser("ana@example.com", "OWNER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameProductIsRejectedTwiceForOneUserButAllowedForAnother() {
        long ana = insertUser("ana@example.com", "USER");
        long dan = insertUser("dan@example.com", "USER");
        insertItem(ana, "Pâine", "paine");
        insertItem(dan, "Pâine", "paine");

        assertThat(itemCount()).isEqualTo(2);
        assertThatThrownBy(() -> insertItem(ana, "paine", "paine"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void itemNeedsAnExistingUser() {
        assertThatThrownBy(() -> insertItem(-1, "Pâine", "paine"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingAUserDeletesOnlyTheirList() {
        long ana = insertUser("ana@example.com", "USER");
        long dan = insertUser("dan@example.com", "USER");
        insertItem(ana, "Pâine", "paine");
        insertItem(dan, "Lapte", "lapte");

        jdbcTemplate.update("DELETE FROM users WHERE id = ?", ana);

        assertThat(jdbcTemplate.queryForList("SELECT user_id FROM shopping_list_items", Long.class))
                .containsExactly(dan);
    }

    private String setting(String key) {
        return jdbcTemplate.queryForObject(
                "SELECT setting_value FROM app_settings WHERE setting_key = ?", String.class, key);
    }

    private long insertUser(String email, String role) {
        jdbcTemplate.update(
                "INSERT INTO users (email, password_hash, role, created_at) VALUES (?, 'hash', ?, CURRENT_TIMESTAMP)",
                email, role);
        return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private void insertItem(long userId, String name, String normalizedName) {
        jdbcTemplate.update(
                "INSERT INTO shopping_list_items (user_id, name, normalized_name, created_at) "
                        + "VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                userId, name, normalizedName);
    }

    private int itemCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shopping_list_items", Integer.class);
    }
}
