package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class TaxonomyMigrationIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private WebSearchService webSearchService;

    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void allCategoriesAreImported() {
        assertThat(count("SELECT COUNT(*) FROM taxonomy_categories")).isEqualTo(14606);
        assertThat(count("SELECT COUNT(*) FROM taxonomy_categories WHERE level = 0")).isEqualTo(26);
    }

    @Test
    void everyCategoryIsOneLevelBelowItsParent() {
        assertThat(count("""
                SELECT COUNT(*) FROM taxonomy_categories child
                LEFT JOIN taxonomy_categories parent ON parent.id = child.parent_id
                WHERE child.level > 0 AND (parent.id IS NULL OR child.level <> parent.level + 1)
                """)).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            hb-1-16  | hb-1   | Medicamente    | Medicine & Drugs | 518
            fb-2-1   | fb-2   | Brutărie       | Bakery           | 1876
            hb       | NULL   | Sănătate și frumusețe | Health & Beauty | 469
            na       | NULL   | Fără categorie | Uncategorized    | NULL
            """, nullValues = "NULL")
    void categoryKeepsItsNamesParentAndGoogleId(
            String id, String parentId, String nameRo, String nameEn, String googleId) {
        assertThat(jdbcTemplate.queryForMap(
                "SELECT parent_id, name_ro, name_en, google_id FROM taxonomy_categories WHERE id = ?", id))
                .containsEntry("parent_id", parentId)
                .containsEntry("name_ro", nameRo)
                .containsEntry("name_en", nameEn)
                .containsEntry("google_id", googleId);
    }

    @Test
    void everyTopLevelCategoryIsMapped() {
        assertThat(jdbcTemplate.queryForList("""
                SELECT category.id FROM taxonomy_categories category
                LEFT JOIN category_mappings mapping ON mapping.category_id = category.id
                WHERE category.level = 0 AND mapping.category_id IS NULL
                """, String.class)).isEmpty();
    }

    @Test
    void osmTagsAreKeyValuePairs() {
        List<String> tags = jdbcTemplate.queryForList(
                        "SELECT osm_tags FROM category_mappings WHERE searchable", String.class).stream()
                .flatMap(value -> Arrays.stream(value.split(",")))
                .toList();

        assertThat(tags).isNotEmpty().allMatch(tag -> tag.matches("(shop|amenity)=[a-z_-]+"));
    }

    @Test
    void medicinesAreSearchedOnlyInPharmacies() {
        assertThat(osmTags("hb-1-16")).isEqualTo("amenity=pharmacy");
    }

    @Test
    void foodIsNotSearchedInGeneralStores() {
        assertThat(jdbcTemplate.queryForList("""
                SELECT category_id FROM category_mappings
                WHERE (category_id = 'fb' OR category_id LIKE 'fb-%') AND osm_tags LIKE '%shop=general%'
                """, String.class)).isEmpty();
        assertThat(osmTags("fb")).isEqualTo("shop=supermarket,shop=convenience,shop=grocery");
        assertThat(osmTags("fb-2-1"))
                .isEqualTo("shop=bakery,shop=pastry,shop=supermarket,shop=convenience,shop=grocery");
        assertThat(osmTags("na")).isEqualTo("shop=general,shop=department_store,shop=variety_store");
    }

    @Test
    void servicesSoftwareAndAddOnsAreNotSearched() {
        assertThat(jdbcTemplate.queryForList(
                "SELECT category_id FROM category_mappings WHERE NOT searchable", String.class))
                .containsExactlyInAnyOrder("pa", "se", "so");
    }

    @Test
    void placesIsCalledAtMostTwicePerCategory() {
        List<String> tooExpensive = jdbcTemplate.query(
                "SELECT category_id, places_types, places_keywords FROM category_mappings",
                (row, index) -> Math.min(1, size(row.getString("places_types")))
                        + size(row.getString("places_keywords")) > 2
                        ? row.getString("category_id") : "").stream()
                .filter(id -> !id.isEmpty())
                .toList();

        assertThat(tooExpensive).isEmpty();
    }

    @Test
    void placesIsNotAskedForStoresOfAnyKind() {
        assertThat(jdbcTemplate.queryForList(
                "SELECT category_id FROM category_mappings WHERE places_types = 'store'", String.class)).isEmpty();
        assertThat(osmTags("bu")).isEqualTo(osmTags("na"));
        assertThat(osmTags("gc")).isEqualTo(osmTags("na"));
    }

    @Test
    void searchableMappingNeedsOsmTags() {
        assertThatThrownBy(() -> insertMapping("ap-1", true, ""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mappingThatIsNotSearchedCannotHaveTags() {
        assertThatThrownBy(() -> insertMapping("ap-1", false, "shop=pet"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mappingNeedsAnExistingCategory() {
        assertThatThrownBy(() -> insertMapping("missing", true, "shop=pet"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }

    private String osmTags(String categoryId) {
        return jdbcTemplate.queryForObject(
                "SELECT osm_tags FROM category_mappings WHERE category_id = ?", String.class, categoryId);
    }

    private int size(String values) {
        return values.isEmpty() ? 0 : values.split(",").length;
    }

    private void insertMapping(String categoryId, boolean searchable, String osmTags) {
        jdbcTemplate.update(
                "INSERT INTO category_mappings (category_id, searchable, osm_tags) VALUES (?, ?, ?)",
                categoryId, searchable, osmTags);
    }
}
