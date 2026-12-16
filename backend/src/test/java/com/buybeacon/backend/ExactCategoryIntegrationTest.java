package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.model.MainCategory;
import com.buybeacon.backend.service.CategorySearchService;
import com.buybeacon.backend.service.ProductCategoryService;
import com.buybeacon.backend.service.TaxonomyService;
import com.buybeacon.backend.service.WebSearchService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExactCategoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CategorySearchService categorySearchService;
    @Autowired
    private TaxonomyService taxonomyService;
    @Autowired
    private ProductCategoryService productCategoryService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @ParameterizedTest
    @CsvSource({
            "pâine, fb-2-1-3", "paine, fb-2-1-3", "cafea, fb-1-3", "iaurt, fb-2-6-8", "oua, fb-2-12-1",
            "zahar, fb-2-5-30", "bere, fb-1-1-1", "rosii, fb-2-10-8-51", "carne, fb-2-12-2", "suc, fb-1-7-1",
            "bec, hg-13-7", "cuie, ha-6-14-2", "sampon, hb-3-10-13-3", "pasta de dinti, hb-3-12-19",
            "hartie igienica, hg-10-7-4", "hrana pisici, ap-2-2-1", "detergent, hg-10-9-17", "tricou, aa-1-13-8",
            "paracetamol, hb-1-16-4"})
    void commonProductsGetTheRightFirstSuggestion(String product, String categoryId) {
        assertThat(categorySearchService.search(product)).first()
                .extracting(CategorySuggestionDto::id).isEqualTo(categoryId);
    }

    @ParameterizedTest
    @CsvSource({
            "ciocan, Ciocane", "surubelnita, Șurubelnițe", "papusa, Păpuși", "minge, Mingi de baschet",
            "caiet, Caiete de notițe", "ruj, Rujuri", "scutec, Scutece"})
    void singularFindsThePlural(String product, String categoryName) {
        assertThat(categorySearchService.search(product)).extracting(CategorySuggestionDto::name)
                .contains(categoryName);
    }

    @Test
    void unknownWordsDoNotHideTheProduct() {
        assertThat(categorySearchService.search("iaurt grecesc marca x")).first()
                .extracting(CategorySuggestionDto::id).isEqualTo("fb-2-6-8");
    }

    @Test
    void unfinishedWordAlreadyGivesSuggestions() {
        assertThat(categorySearchService.search("surub")).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "de", "%", "'; --", "qwerty", "zzzz"})
    void nothingIsSuggestedWithoutAMatch(String query) {
        assertThat(categorySearchService.search(query)).isEmpty();
    }

    @Test
    void genericCategoryIsNeverSuggested() {
        assertThat(categorySearchService.search("fara categorie")).extracting(CategorySuggestionDto::id)
                .doesNotContain("na");
    }

    @Test
    void categoriesThatAreNotSearchedAreNotSuggested() {
        assertThat(categorySearchService.search("cafea")).isNotEmpty();

        jdbcTemplate.update("""
                UPDATE category_mappings
                SET searchable = FALSE, osm_tags = '', places_types = '', places_keywords = ''
                WHERE category_id = 'fb-1-3'
                """);
        entityManager.clear();

        assertThat(categorySearchService.search("cafea")).extracting(CategorySuggestionDto::id)
                .noneMatch(id -> id.equals("fb-1-3") || id.startsWith("fb-1-3-"));
    }

    @Test
    void searchIsPublicAndLimited() throws Exception {
        mockMvc.perform(get("/api/taxonomy/search").param("q", "lapte"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].name").value("Lapte"))
                .andExpect(jsonPath("$[0].parentName").isNotEmpty());
    }

    @Test
    void mainCategoriesDoNotIncludeTheGenericOne() throws Exception {
        mockMvc.perform(get("/api/taxonomy/main-categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(MainCategory.values().length))
                .andExpect(jsonPath("$[0].id").value("fb"))
                .andExpect(jsonPath("$[0].name").value("Alimentar"))
                .andExpect(jsonPath("$[?(@.id == 'na')]").isEmpty());
    }

    @ParameterizedTest
    @EnumSource(MainCategory.class)
    void mainCategoryExistsAndIsSearched(MainCategory category) {
        assertThat(taxonomyService.findExactCategory(category.getTaxonomyId())).isPresent();
        assertThat(taxonomyService.resolveShopTypes(category.getTaxonomyId()).searchable()).isTrue();
    }

    @Test
    void exactCategoryIsSavedAndReturned() throws Exception {
        save("{\"product\":\"Iaurt\",\"categoryId\":\"fb-2-6-8\"}").andExpect(status().isOk());

        lookup("iaurt")
                .andExpect(jsonPath("$.known").value(true))
                .andExpect(jsonPath("$.category").value("supermarket"))
                .andExpect(jsonPath("$.categoryId").value("fb-2-6-8"))
                .andExpect(jsonPath("$.categoryName").value("Iaurt"))
                .andExpect(jsonPath("$.shopGroup").value("fb-2-6"));
        assertThat(productCategoryService.findShopTypes("iaurt").osmTags()).contains("shop=dairy");
    }

    @Test
    void genericCategoryFromTheOldAppHasNoExactCategory() throws Exception {
        save("{\"product\":\"caiet\",\"category\":\"store\"}").andExpect(status().isOk());

        lookup("caiet")
                .andExpect(jsonPath("$.known").value(true))
                .andExpect(jsonPath("$.category").value("store"))
                .andExpect(jsonPath("$.categoryId").value(nullValue()))
                .andExpect(jsonPath("$.shopGroup").value(nullValue()));
    }

    @Test
    void oneRealCategoryWinsOverManyGenericOnes() throws Exception {
        save("{\"product\":\"caiet\",\"category\":\"store\"}");
        save("{\"product\":\"caiet\",\"category\":\"store\"}");
        save("{\"product\":\"caiet\",\"categoryId\":\"os\"}").andExpect(status().isOk());

        lookup("caiet").andExpect(jsonPath("$.categoryId").value("os"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"na", "se", "so-1", "xx-99", ""})
    void categoryThatCannotBeSearchedIsNotSaved(String categoryId) throws Exception {
        save("{\"product\":\"caiet\",\"categoryId\":\"" + categoryId + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_CATEGORY"));

        lookup("caiet").andExpect(jsonPath("$.known").value(false));
    }

    @Test
    void foodSubcategoriesSearchTheSamePlacesAsGeneralFood() {
        assertThat(jdbcTemplate.queryForList("""
                SELECT places_types FROM category_mappings
                WHERE category_id IN ('fb-1-1', 'fb-1-3', 'fb-1-14', 'fb-2-1', 'fb-2-3', 'fb-2-6', 'fb-2-10', 'fb-2-12')
                """, String.class))
                .hasSize(8)
                .allMatch(types -> types.endsWith("supermarket,grocery_store,convenience_store"));
    }

    private ResultActions save(String body) throws Exception {
        return mockMvc.perform(post("/api/products/category").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions lookup(String product) throws Exception {
        return mockMvc.perform(get("/api/products/category").param("product", product)).andExpect(status().isOk());
    }
}
