package com.buybeacon.backend;

import com.buybeacon.backend.model.PlacesCategory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTaxonomyCodesMigrationTest {

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createDatabaseBeforeTheMigration() {
        dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        jdbcTemplate = new JdbcTemplate(dataSource);
        migrateTo("4");
    }

    @ParameterizedTest
    @EnumSource(PlacesCategory.class)
    void savedProductGetsTheTaxonomyCode(PlacesCategory category) {
        insert("places_type", "lapte", category.getCode());

        migrateTo("5");

        assertThat(categoryOf("lapte")).isEqualTo(category.getTaxonomyId());
    }

    @Test
    void unknownCodeBecomesTheGenericCategory() {
        insert("places_type", "lapte", "bakery");

        migrateTo("5");

        assertThat(categoryOf("lapte")).isEqualTo(PlacesCategory.STORE.getTaxonomyId());
    }

    @Test
    void allSubmissionsAreKept() {
        insert("places_type", "lapte", "supermarket");
        insert("places_type", "lapte", "supermarket");
        insert("places_type", "lapte", "pharmacy");

        migrateTo("5");

        assertThat(jdbcTemplate.queryForList(
                "SELECT category_id FROM product_category_submission ORDER BY id", String.class))
                .containsExactly("fb", "fb", "hb-1-16");
    }

    @Test
    void newSubmissionNeedsAnExistingCategory() {
        migrateTo("5");

        assertThatThrownBy(() -> insert("category_id", "lapte", "supermarket"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource).target(version).load().migrate();
    }

    private void insert(String column, String product, String code) {
        jdbcTemplate.update(
                "INSERT INTO product_category_submission (normalized_product, " + column + ", submitted_at) "
                        + "VALUES (?, ?, CURRENT_TIMESTAMP)",
                product, code);
    }

    private String categoryOf(String product) {
        return jdbcTemplate.queryForObject(
                "SELECT category_id FROM product_category_submission WHERE normalized_product = ?",
                String.class, product);
    }
}
