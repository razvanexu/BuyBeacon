package com.buybeacon.backend.service;

import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TaxonomyServiceImp.class)
class TaxonomyServiceTest {

    private static final ShopTypes PHARMACY =
            new ShopTypes(true, List.of("amenity=pharmacy"), List.of("pharmacy"), List.of());
    private static final ShopTypes FOOD = new ShopTypes(
            true,
            List.of("shop=supermarket", "shop=convenience", "shop=grocery", "shop=general"),
            List.of("supermarket", "grocery_store", "convenience_store"),
            List.of());
    private static final ShopTypes GENERIC = new ShopTypes(
            true,
            List.of("shop=general", "shop=department_store", "shop=variety_store"),
            List.of("store"),
            List.of());
    private static final ShopTypes NOT_SEARCHED = new ShopTypes(false, List.of(), List.of(), List.of());

    @Autowired
    private TaxonomyService taxonomyService;

    @Autowired
    private CategoryMappingRepository mappingRepository;

    @Test
    void categoryWithItsOwnMappingUsesIt() {
        assertThat(taxonomyService.resolveShopTypes("hb-1-16")).isEqualTo(PHARMACY);
    }

    @Test
    void categoryWithoutMappingUsesItsParent() {
        assertThat(taxonomyService.resolveShopTypes("hb-1-16-2")).isEqualTo(PHARMACY);
    }

    @Test
    void categoryWithoutMappedParentUsesItsGrandparent() {
        assertThat(taxonomyService.resolveShopTypes("fb-1-9")).isEqualTo(FOOD);
    }

    @Test
    void ownMappingReplacesTheParentMapping() {
        assertThat(taxonomyService.resolveShopTypes("fb-3-7").osmTags())
                .containsExactly("shop=e-cigarette", "shop=tobacco");
    }

    @ParameterizedTest
    @ValueSource(strings = {"so", "so-1"})
    void softwareIsNotSearched(String categoryId) {
        assertThat(taxonomyService.resolveShopTypes(categoryId)).isEqualTo(NOT_SEARCHED);
    }

    @Test
    void searchedCategoryUnderOneThatIsNotSearchedKeepsItsMapping() {
        ShopTypes videoGames = taxonomyService.resolveShopTypes("so-3");

        assertThat(videoGames.searchable()).isTrue();
        assertThat(videoGames.osmTags()).contains("shop=video_games");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "missing", "fb-1-9-missing"})
    void unknownCategoryUsesTheGenericMapping(String categoryId) {
        assertThat(taxonomyService.resolveShopTypes(categoryId)).isEqualTo(GENERIC);
    }

    @ParameterizedTest
    @EnumSource(PlacesCategory.class)
    void placesCategorySurvivesTheRoundTrip(PlacesCategory category) {
        assertThat(taxonomyService.toPlacesCategory(category.getTaxonomyId())).isEqualTo(category);
    }

    @ParameterizedTest
    @CsvSource({
            "fb-1-9, SUPERMARKET",
            "hb-1-16-2, PHARMACY",
            "el-4-8-5, ELECTRONICS_STORE",
            "hb-3, STORE",
            "me-2, STORE",
            "missing, STORE"
    })
    void detailedCategoryUsesTheNearestPlacesCategory(String categoryId, PlacesCategory expected) {
        assertThat(taxonomyService.toPlacesCategory(categoryId)).isEqualTo(expected);
    }

    @Test
    void missingGenericMappingIsReported() {
        mappingRepository.deleteById(TaxonomyServiceImp.GENERIC_CATEGORY);
        mappingRepository.flush();

        assertThatThrownBy(() -> taxonomyService.resolveShopTypes("missing"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TaxonomyServiceImp.GENERIC_CATEGORY);
    }
}
