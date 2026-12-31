package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.MainCategory;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.ProductCategoryVoteRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.CategorySearchService;
import com.buybeacon.backend.service.JwtTokenService;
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

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
    @Autowired
    private UserRepository users;
    @Autowired
    private JwtTokenService tokens;
    @Autowired
    private ProductCategoryVoteRepository votes;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void accountsCanCorrectCategoriesAndModerateConflictingVotes() throws Exception {
        User ana = createVoter("ana-category", UserRole.USER);
        User dan = createVoter("dan-category", UserRole.USER);
        User admin = createVoter("admin-category", UserRole.ADMIN);
        productCategoryService.saveExactCategory("BB67 test", "fb-2-1-3");
        entityManager.flush();
        getSharedCategory("fb-2-1-3");

        vote(ana, "ha-6-14-2");
        vote(dan, "fb-2-1-3");
        vote(dan, "fb-2-1-3");
        getSharedCategory("ha-6-14-2");
        mockMvc.perform(get("/api/products/category").param("product", "BB67 TEST")
                        .header("Authorization", bearer(dan)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoryId").value("fb-2-1-3"));

        var foodShops = taxonomyService.resolveShopTypes("fb-2-1-3");
        when(webSearchService.findShopLocations(foodShops, null, null)).thenReturn(List.of());
        mockMvc.perform(post("/api/shops/find").header("Authorization", bearer(dan))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"products\":[\"BB67 test\"]}"))
                .andExpect(status().isOk());
        verify(webSearchService).findShopLocations(foodShops, null, null);

        mockMvc.perform(get("/api/admin/product-categories/disputes").header("Authorization", bearer(dan)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/product-categories/disputes").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].product").value("bb67 test"))
                .andExpect(jsonPath("$[0].fixed").value(false))
                .andExpect(jsonPath("$[0].category.id").value("ha-6-14-2"))
                .andExpect(jsonPath("$[0].category.name").value("Cuie"))
                .andExpect(jsonPath("$[0].category.parentName").isNotEmpty())
                .andExpect(jsonPath("$[0].choices[*].category.id").value(containsInAnyOrder("ha-6-14-2", "fb-2-1-3")))
                .andExpect(jsonPath("$[0].choices[*].votes").value(contains(1, 1)));
        mockMvc.perform(put("/api/admin/product-categories/override").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"BB67 test\",\"categoryId\":\"fb-2-1-3\"}"))
                .andExpect(status().isNoContent());
        getSharedCategory("fb-2-1-3");

        vote(ana, "fb-2-1-3");
        mockMvc.perform(delete("/api/admin/product-categories/override").header("Authorization", bearer(admin))
                        .param("product", "BB67 test"))
                .andExpect(status().isNoContent());
        getSharedCategory("fb-2-1-3");
        mockMvc.perform(get("/api/admin/product-categories/disputes").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(delete("/api/admin/product-categories/votes").header("Authorization", bearer(admin))
                        .param("product", "BB67 test").param("userId", ana.getId().toString()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/product-categories/votes").header("Authorization", bearer(admin))
                        .param("product", "BB67 test"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void unsettledDisputesComeFirstAndSettledOnesStayVisible() throws Exception {
        User admin = createVoter("admin-order", UserRole.ADMIN);
        List<User> voters = List.of(createVoter("ana-order", UserRole.USER), createVoter("dan-order", UserRole.USER),
                createVoter("eva-order", UserRole.USER));
        voteAll("bb75 mic", voters, "fb-1-3", "fb-2-1-3");
        voteAll("bb75 mare", voters, "fb-1-3", "fb-2-1-3", "fb-1-3");
        voteAll("bb75 fixat", voters, "fb-1-3", "fb-2-1-3", "fb");
        voteAll("bb75 la fel", voters, "fb-1-3", "fb-1-3", "fb-1-3");
        fix(admin, "bb75 fixat", "fb-2-1-3");
        fix(admin, "bb75 fara voturi", "fb");

        disputes(admin, 0, 50)
                .andExpect(jsonPath("$[*].product").value(
                        contains("bb75 mare", "bb75 mic", "bb75 fixat", "bb75 fara voturi")))
                .andExpect(jsonPath("$[*].fixed").value(contains(false, false, true, true)))
                .andExpect(jsonPath("$[*].category.id").value(contains("fb-1-3", "fb-1-3", "fb-2-1-3", "fb")))
                .andExpect(jsonPath("$[0].choices[*].votes").value(contains(2, 1)))
                .andExpect(jsonPath("$[2].choices.length()").value(3))
                .andExpect(jsonPath("$[3].category.parentName").value(nullValue()))
                .andExpect(jsonPath("$[3].choices").isEmpty());
        disputes(admin, 1, 2).andExpect(jsonPath("$[*].product").value(contains("bb75 mic", "bb75 fixat")));
        disputes(admin, 4, 2).andExpect(jsonPath("$").isEmpty());
    }

    private void voteAll(String product, List<User> voters, String... categoryIds) {
        for (int i = 0; i < categoryIds.length; i++) {
            votes.saveVote(product, voters.get(i).getId(), categoryIds[i]);
        }
    }

    private void fix(User admin, String product, String categoryId) throws Exception {
        mockMvc.perform(put("/api/admin/product-categories/override").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"" + product + "\",\"categoryId\":\"" + categoryId + "\"}"))
                .andExpect(status().isNoContent());
    }

    private ResultActions disputes(User admin, int offset, int limit) throws Exception {
        return mockMvc.perform(get("/api/admin/product-categories/disputes").header("Authorization", bearer(admin))
                        .param("offset", String.valueOf(offset)).param("limit", String.valueOf(limit)))
                .andExpect(status().isOk());
    }

    private User createVoter(String name, UserRole role) {
        return users.saveAndFlush(new User(name + "@example.com", "hash", role, Instant.now()));
    }

    private String bearer(User user) {
        return "Bearer " + tokens.issueToken(user).token();
    }

    private void vote(User user, String categoryId) throws Exception {
        mockMvc.perform(post("/api/products/category").header("Authorization", bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"BB67 test\",\"categoryId\":\"" + categoryId + "\"}"))
                .andExpect(status().isOk());
    }

    private void getSharedCategory(String categoryId) throws Exception {
        mockMvc.perform(get("/api/products/category").param("product", "BB67 test"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoryId").value(categoryId));
    }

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
        assertThat(productCategoryService.findTaxonomyId("iaurt")).contains("fb-2-6-8");
        assertThat(taxonomyService.resolveShopTypes("fb-2-6-8").osmTags()).contains("shop=dairy");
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
