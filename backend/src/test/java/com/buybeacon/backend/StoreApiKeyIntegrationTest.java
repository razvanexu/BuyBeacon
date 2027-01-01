package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.StoreAdminService;
import com.buybeacon.backend.service.StoreService;
import com.buybeacon.backend.service.WebSearchService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StoreApiKeyIntegrationTest {

    private static final String PASSWORD = "parola-buna";
    private static final String UPLOAD = "/api/store/products";
    private static final String FILE = "nume;categorie;stoc\nLapte Zuzu 1L;;12\nXyzq;;0";
    private static final int WRONG_KEYS_PER_CLIENT = 100;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CompanyAccountRepository companyAccountRepository;
    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private StoreService storeService;
    @Autowired
    private StoreAdminService storeAdminService;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private final String client = "client-" + UUID.randomUUID();
    private User admin;
    private CompanyDto first;
    private CompanyDto second;
    private StoreDto store;

    @BeforeEach
    void createAccounts() {
        userRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM companies");
        admin = accountService.create("admin@example.com", PASSWORD, UserRole.ADMIN);
        first = companyAdminService.createCompany(admin.getId(), "Prima", "prima@example.com", PASSWORD);
        second = companyAdminService.createCompany(admin.getId(), "A doua", "adoua@example.com", PASSWORD);
        store = add(first, "Colț");
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of());
    }

    @Test
    void aProgramReplacesTheProductsOfItsStore() throws Exception {
        StoreDto other = add(first, "Alt magazin");
        String key = createKey(first, store);

        upload(key, "nume\nPâine veche").andExpect(status().isOk());
        upload(key, FILE).andExpect(status().isOk())
                .andExpect(jsonPath("$.products").value(2))
                .andExpect(jsonPath("$.withoutCategory", contains("Xyzq")));

        products(store).andExpect(jsonPath("$.products[*].name", contains("Lapte Zuzu 1L", "Xyzq")))
                .andExpect(jsonPath("$.products[0].stock").value(12))
                .andExpect(jsonPath("$.products[0].availability").value("IN_STOCK"));
        products(other).andExpect(jsonPath("$.products.length()").value(0));
        findShops("lapte").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].companyStoreId").value("store:" + store.id()));
    }

    @Test
    void theKeyIsShownOnceAndOnlyItsHashIsSaved() throws Exception {
        String key = createKey(first, store);

        assertThat(key).matches("bb_[A-Za-z0-9_-]{43}");
        assertThat(jdbcTemplate.queryForObject("SELECT api_key_hash FROM stores WHERE id = ?", String.class, store.id()))
                .matches("[0-9a-f]{64}");
        String stores = send(HttpMethod.GET, "/api/company/stores", token(first)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].apiKeyCreatedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].version").value(store.version()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(stores).doesNotContain(key, "Hash");
    }

    @Test
    void aNewKeyReplacesTheOldOneUntilItIsStopped() throws Exception {
        String old = createKey(first, store);
        String current = createKey(first, store, "?replace=true");

        uploadIsRefused(old, 401, "INVALID_API_KEY");
        upload(current, FILE).andExpect(status().isOk());

        for (int i = 0; i < 2; i++) {
            send(HttpMethod.DELETE, keyPath(store), token(first)).andExpect(status().isNoContent());
        }
        uploadIsRefused(current, 401, "INVALID_API_KEY");
        send(HttpMethod.GET, "/api/company/stores", token(first))
                .andExpect(jsonPath("$[0].apiKeyCreatedAt").isEmpty());
        products(store).andExpect(jsonPath("$.products.length()").value(2));
    }

    @Test
    void aKeyInUseIsReplacedOnlyWhenAsked() throws Exception {
        String key = createKey(first, store);

        for (String query : List.of("", "?replace=false")) {
            send(HttpMethod.POST, keyPath(store) + query, token(first)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("API_KEY_EXISTS"))
                    .andExpect(jsonPath("$.key").doesNotExist());
        }
        upload(key, FILE).andExpect(status().isOk());

        send(HttpMethod.DELETE, keyPath(store), token(first)).andExpect(status().isNoContent());
        upload(createKey(first, store), FILE).andExpect(status().isOk());
    }

    @Test
    void aMissingOrWrongKeyIsRefused() throws Exception {
        String key = createKey(first, store);
        String hash = jdbcTemplate.queryForObject(
                "SELECT api_key_hash FROM stores WHERE id = ?", String.class, store.id());

        for (String wrong : new String[]{null, "", "bb_", key.toLowerCase(), key + "a", hash, token(first)}) {
            uploadIsRefused(wrong, 401, "INVALID_API_KEY");
        }
        products(store).andExpect(jsonPath("$.products.length()").value(0));
    }

    @Test
    void onlyTheCompanyOfTheStoreHandlesItsKey() throws Exception {
        String key = createKey(first, store);

        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.DELETE)) {
            send(method, keyPath(store), token(second)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
            send(method, keyPath(store), jwtTokenService.issueToken(admin).token()).andExpect(status().isUnauthorized());
            send(method, keyPath(store), null).andExpect(status().isUnauthorized());
        }
        upload(key, FILE).andExpect(status().isOk());
    }

    @Test
    void aFileWithoutProductsOrWithWrongRowsChangesNothing() throws Exception {
        String key = createKey(first, store);
        upload(key, FILE).andExpect(status().isOk());

        upload(key, "nume;categorie;stoc\n").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_PRODUCT_FILE"))
                .andExpect(jsonPath("$.error").value("The product file has no products. Nothing was changed."));
        mockMvc.perform(request(HttpMethod.PUT, UPLOAD + "?removeAll=true").header("X-Api-Key", key)
                .contentType("text/csv").content("nume\n")).andExpect(status().isBadRequest());
        uploadIsRefused(key, "", 400, "INVALID_PRODUCT_FILE");
        upload(key, "nume;stoc\nLapte;mult").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_ROWS"))
                .andExpect(jsonPath("$.rows[0].problem").value("INVALID_STOCK"));

        products(store).andExpect(jsonPath("$.products[*].name", contains("Lapte Zuzu 1L", "Xyzq")));
    }

    @Test
    void aFileSentAsAFormSaysWhichContentTypeToUse() throws Exception {
        mockMvc.perform(request(HttpMethod.PUT, UPLOAD).header("X-Api-Key", createKey(first, store))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).content(FILE.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("text/csv")));
    }

    @Test
    void aDisabledStoreIsRefusedUntilItIsActiveAgain() throws Exception {
        String key = createKey(first, store);

        storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", version());
        entityManager.flush();
        uploadIsRefused(key, 409, "STORE_DISABLED");

        storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.ACTIVE, null, version());
        entityManager.flush();
        upload(key, FILE).andExpect(status().isOk());
    }

    @Test
    void aDisabledCompanyIsRefusedUntilItIsEnabledAgain() throws Exception {
        String key = createKey(first, store);

        companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);
        entityManager.flush();
        uploadIsRefused(key, 403, "ACCOUNT_DISABLED");

        companyAdminService.updateCompany(admin.getId(), first.id(), null, true, null, null);
        entityManager.flush();
        upload(key, FILE).andExpect(status().isOk());
    }

    @Test
    void theKeyOfADeletedStoreStopsWorking() throws Exception {
        String key = createKey(first, store);

        storeService.deleteStore(session(first), store.id(), version());
        entityManager.flush();

        uploadIsRefused(key, 401, "INVALID_API_KEY");
    }

    @Test
    void aMovedStoreIsShownAgainAfterTheNextUpload() throws Exception {
        String key = createKey(first, store);
        upload(key, FILE).andExpect(status().isOk());
        storeService.updateStore(session(first), store.id(), new SaveStoreRequestDto(
                "Colț", "Str. Nouă 2", 44.4505, 26.07, null, null, version()));
        entityManager.flush();
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));

        upload(key, FILE).andExpect(status().isOk());

        findShops("lapte").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].latitude").value(44.4505));
    }

    @Test
    void onlyWrongKeysBlockAnAddressForAWhile() throws Exception {
        String key = createKey(first, store);
        upload(key, FILE).andExpect(status().isOk());
        for (int i = 0; i < WRONG_KEYS_PER_CLIENT; i++) {
            uploadIsRefused("bb_" + i, 401, "INVALID_API_KEY");
        }

        uploadIsRefused("bb_wrong", 429, "TOO_MANY_ATTEMPTS");
        uploadIsRefused(key, 429, "TOO_MANY_ATTEMPTS");
        upload(key, FILE, client + "-2").andExpect(status().isOk());
    }

    @Test
    void theAnswerWithTheKeyIsNotCached() throws Exception {
        send(HttpMethod.POST, keyPath(store), token(first)).andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
    }

    private void uploadIsRefused(String key, int status, String code) throws Exception {
        uploadIsRefused(key, FILE, status, code);
    }

    private void uploadIsRefused(String key, String file, int status, String code) throws Exception {
        upload(key, file).andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    private ResultActions upload(String key, String file) throws Exception {
        return upload(key, file, client);
    }

    private ResultActions upload(String key, String file, String clientIp) throws Exception {
        var builder = request(HttpMethod.PUT, UPLOAD).header("CF-Connecting-IP", clientIp)
                .contentType("text/csv").content(file.getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(key == null ? builder : builder.header("X-Api-Key", key));
    }

    private String createKey(CompanyDto company, StoreDto target) throws Exception {
        return createKey(company, target, "");
    }

    private String createKey(CompanyDto company, StoreDto target, String query) throws Exception {
        return JsonPath.read(send(HttpMethod.POST, keyPath(target) + query, token(company))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString(), "$.key");
    }

    private ResultActions products(StoreDto target) throws Exception {
        return send(HttpMethod.GET, "/api/company/stores/" + target.id() + "/products", token(first))
                .andExpect(status().isOk());
    }

    private ResultActions findShops(String product) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, "/api/shops/find").contentType(MediaType.APPLICATION_JSON)
                .content("{\"products\":[\"" + product + "\"],\"latitude\":44.4501,\"longitude\":26.0701}"))
                .andExpect(status().isOk());
    }

    private String keyPath(StoreDto target) {
        return "/api/company/stores/" + target.id() + "/api-key";
    }

    private StoreDto add(CompanyDto company, String name) {
        return storeService.addStore(session(company),
                new SaveStoreRequestDto(name, "Str. Mare 1", 44.45, 26.07, null, null, null));
    }

    private int version() {
        return storeService.getStores(session(first)).getFirst().version();
    }

    private CompanySession session(CompanyDto company) {
        CompanyAccount account = companyAccountRepository.findAdmin(company.id()).orElseThrow();
        return new CompanySession(account.getId(), account.getTokenVersion());
    }

    private String token(CompanyDto company) {
        return jwtTokenService.issueToken(companyAccountRepository.findAdmin(company.id()).orElseThrow()).token();
    }

    private ResultActions send(HttpMethod method, String path, String token) throws Exception {
        var builder = request(method, path);
        return mockMvc.perform(token == null ? builder : builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
