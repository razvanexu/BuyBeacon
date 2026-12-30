package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.AppSettingsService;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.TaxonomyService;
import com.buybeacon.backend.service.WebSearchService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SearchAdminIntegrationTest {

    private static final String SETTINGS = "/api/admin/settings";
    private static final String MAPPINGS = "/api/admin/category-mappings";
    private static final String COFFEE = MAPPINGS + "/fb-1-3";
    private static final String ONE_TAG = "{\"osmTags\":[\"shop=coffee\"]}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private AppSettingsService appSettingsService;
    @Autowired
    private TaxonomyService taxonomyService;
    @Autowired
    private CategoryMappingRepository mappingRepository;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private String admin;
    private String user;

    @BeforeEach
    void createAccounts() {
        userRepository.deleteAll();
        admin = bearer(accountService.create("admin@example.com", "parola-buna", UserRole.ADMIN));
        user = bearer(accountService.create("ana@example.com", "parola-buna", UserRole.USER));
    }

    @Test
    void onlyAdminsReachTheEndpoints() throws Exception {
        ShopTypes before = taxonomyService.resolveShopTypes("fb-1-3");
        for (String token : new String[]{null, user}) {
            int expected = token == null ? 401 : 403;
            send(HttpMethod.GET, SETTINGS, token, null).andExpect(status().is(expected));
            send(HttpMethod.PATCH, SETTINGS, token, "{\"placesEnabled\":false}").andExpect(status().is(expected));
            send(HttpMethod.GET, MAPPINGS, token, null).andExpect(status().is(expected));
            send(HttpMethod.PUT, COFFEE, token, ONE_TAG).andExpect(status().is(expected));
            send(HttpMethod.DELETE, COFFEE, token, null).andExpect(status().is(expected));
        }

        reload();
        assertThat(appSettingsService.placesEnabled()).isTrue();
        assertThat(taxonomyService.resolveShopTypes("fb-1-3")).isEqualTo(before);
    }

    @Test
    void onlyTheSentSettingsAreChanged() throws Exception {
        send(HttpMethod.GET, SETTINGS, admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestMaxProducts").value(3))
                .andExpect(jsonPath("$.userMaxProducts").value(50))
                .andExpect(jsonPath("$.osmCacheDays").value(7))
                .andExpect(jsonPath("$.placesEnabled").value(true))
                .andExpect(jsonPath("$.placesMinOsmShops").value(5))
                .andExpect(jsonPath("$.placesDailyCap").value(150))
                .andExpect(jsonPath("$.accountEmailsEnabled").value(false));

        send(HttpMethod.PATCH, SETTINGS, admin, "{\"placesEnabled\":false,\"placesDailyCap\":1000}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesEnabled").value(false))
                .andExpect(jsonPath("$.placesDailyCap").value(1000))
                .andExpect(jsonPath("$.guestMaxProducts").value(3));

        reload();
        assertThat(appSettingsService.getSettings()).isEqualTo(new AppSettingsDto(
                3, 50, 7, false, 5, 1000, false, 10, 24, 168));
    }

    @Test
    void accountEmailsCannotBeEnabledWithoutSmtp() throws Exception {
        send(HttpMethod.PATCH, SETTINGS, admin, "{\"accountEmailsEnabled\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SETTING"));
        assertThat(appSettingsService.accountEmailsEnabled()).isFalse();
    }

    @Test
    void changedLimitAppliesToTheNextSearch() throws Exception {
        String search = "{\"products\":[\"a\",\"b\",\"c\",\"d\"],\"latitude\":44.4,\"longitude\":26.1}";
        send(HttpMethod.POST, "/api/shops/find", null, search).andExpect(status().isForbidden());

        send(HttpMethod.PATCH, SETTINGS, admin, "{\"guestMaxProducts\":4}").andExpect(status().isOk());

        send(HttpMethod.POST, "/api/shops/find", null, search).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"guestMaxProducts\":0}", "{\"guestMaxProducts\":51}",
            "{\"userMaxProducts\":0}", "{\"userMaxProducts\":201}",
            "{\"osmCacheDays\":0}", "{\"osmCacheDays\":31}",
            "{\"placesMinOsmShops\":0}", "{\"placesMinOsmShops\":41}",
            "{\"placesDailyCap\":-1}", "{\"placesDailyCap\":1001}",
            "{\"placesEnabled\":false,\"guestMaxProducts\":10,\"placesDailyCap\":5000}"})
    void oneWrongValueChangesNothing(String body) throws Exception {
        AppSettingsDto before = appSettingsService.getSettings();

        send(HttpMethod.PATCH, SETTINGS, admin, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SETTING"));

        reload();
        assertThat(appSettingsService.getSettings()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"places.enabled\":false}", "{\"placesDailyCap\":\"multe\"}", "nu"})
    void requestWithoutAUsableSettingIsRejected(String body) throws Exception {
        send(HttpMethod.PATCH, SETTINGS, admin, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void mappingsAreListedWithTheCategoryName() throws Exception {
        send(HttpMethod.GET, MAPPINGS, admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value((int) mappingRepository.count()))
                .andExpect(jsonPath("$[?(@.categoryId == 'fb-1-3')].categoryName").value("Cafea"))
                .andExpect(jsonPath("$[?(@.categoryId == 'fb-1-3')].placesTypes[0]").value("supermarket"));
    }

    @Test
    void replacedMappingIsUsedByTheNextSearch() throws Exception {
        send(HttpMethod.PUT, COFFEE, admin, """
                {"osmTags":["shop=coffee","shop=e-cigarette","shop=coffee"],
                 "placesTypes":["supermarket","grocery_store"],"placesKeywords":["cafea boabe","prăjitorie"]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Cafea"))
                .andExpect(jsonPath("$.searchable").value(true))
                .andExpect(jsonPath("$.osmTags.length()").value(2));

        reload();
        assertThat(taxonomyService.resolveShopTypes("fb-1-3")).isEqualTo(new ShopTypes(true,
                List.of("shop=coffee", "shop=e-cigarette"), List.of("supermarket", "grocery_store"),
                List.of("cafea boabe", "prăjitorie")));
    }

    @Test
    void newMappingOverridesTheParentUntilItIsDeleted() throws Exception {
        String bread = MAPPINGS + "/fb-2-1-3";
        ShopTypes bakery = taxonomyService.resolveShopTypes("fb-2-1");
        assertThat(taxonomyService.resolveShopTypes("fb-2-1-3")).isEqualTo(bakery);

        send(HttpMethod.PUT, bread, admin, "{\"osmTags\":[\"shop=bakery\"]}").andExpect(status().isOk());
        reload();
        assertThat(taxonomyService.resolveShopTypes("fb-2-1-3").osmTags()).containsExactly("shop=bakery");

        send(HttpMethod.DELETE, bread, admin, null).andExpect(status().isNoContent());
        reload();
        assertThat(taxonomyService.resolveShopTypes("fb-2-1-3")).isEqualTo(bakery);
        send(HttpMethod.DELETE, bread, admin, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MAPPING_NOT_FOUND"));
    }

    @Test
    void categoryCanBeExcludedFromTheSearch() throws Exception {
        send(HttpMethod.PUT, COFFEE, admin, "{\"searchable\":false}").andExpect(status().isOk());

        reload();
        assertThat(taxonomyService.resolveShopTypes("fb-1-3").searchable()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"osmTags\":[]}",
            "{\"osmTags\":[null]}",
            "{\"osmTags\":[\"coffee\"]}",
            "{\"osmTags\":[\"building=yes\"]}",
            "{\"osmTags\":[\"shop=.*\"]}",
            "{\"osmTags\":[\"shop=coffee,shop=tea\"]}",
            "{\"osmTags\":[\"shop=a)$\\\"];out;\"]}",
            "{\"osmTags\":[\"shop=coffee\\n\"]}",
            "{\"osmTags\":[\"shop=coffee\"],\"placesTypes\":[\"Coffee Shop\"]}",
            "{\"osmTags\":[\"shop=coffee\"],\"placesKeywords\":[\"cafea,ceai\"]}",
            "{\"osmTags\":[\"shop=coffee\"],\"placesKeywords\":[\" \"]}",
            "{\"searchable\":false,\"osmTags\":[\"shop=coffee\"]}"})
    void invalidMappingIsRejected(String body) throws Exception {
        ShopTypes before = taxonomyService.resolveShopTypes("fb-1-3");

        send(HttpMethod.PUT, COFFEE, admin, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MAPPING"));

        reload();
        assertThat(taxonomyService.resolveShopTypes("fb-1-3")).isEqualTo(before);
    }

    @Test
    void mappingLongerThanTheColumnIsRejected() throws Exception {
        send(HttpMethod.PUT, COFFEE, admin, "{\"osmTags\":[\"shop=" + "a".repeat(500) + "\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MAPPING"));
    }

    @Test
    void mappingNeedsACategoryFromTheTaxonomy() throws Exception {
        send(HttpMethod.PUT, MAPPINGS + "/xx-99", admin, ONE_TAG)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_CATEGORY"));
    }

    @Test
    void genericMappingCannotBeDeleted() throws Exception {
        send(HttpMethod.DELETE, MAPPINGS + "/na", admin, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANNOT_DELETE_GENERIC_MAPPING"));

        assertThat(mappingRepository.existsById("na")).isTrue();
    }

    private ResultActions send(HttpMethod method, String path, String token, String body) throws Exception {
        var request = request(method, path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private String bearer(User account) {
        return "Bearer " + jwtTokenService.issueToken(account).token();
    }

    private void reload() {
        entityManager.flush();
        entityManager.clear();
    }
}
