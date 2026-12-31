package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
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
import com.buybeacon.backend.service.StoreService;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StoreIntegrationTest {

    private static final String STORES = "/api/company/stores";
    private static final String ADMIN_STORES = "/api/admin/stores";
    private static final String PASSWORD = "parola-buna";
    private static final String SHOP_ID = "osm:node:123";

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
    private JwtTokenService jwtTokenService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;
    @MockitoBean
    private OpenStreetMapOverpassClient openStreetMap;
    @MockitoBean
    private NominatimClient nominatim;

    private User admin;
    private CompanyDto first;
    private CompanyDto second;

    @BeforeEach
    void createAccounts() {
        when(openStreetMap.execute(contains("out center tags;"))).thenAnswer(call -> shopOnTheMap(call.getArgument(0)));
        userRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM companies");
        admin = accountService.create("admin@example.com", PASSWORD, UserRole.ADMIN);
        first = companyAdminService.createCompany(admin.getId(), "Prima", "prima@example.com", PASSWORD);
        second = companyAdminService.createCompany(admin.getId(), "A doua", "adoua@example.com", PASSWORD);
    }

    @Test
    void companyFindsTheMapShopsAroundAPlace() throws Exception {
        when(openStreetMap.execute(anyString())).thenReturn(new ObjectMapper().readTree("""
                {"elements":[{"type":"node","id":5,"lat":44.45,"lon":26.07,
                 "tags":{"name":"Mega Image","shop":"supermarket"}}]}"""));
        String path = "/api/company/map/shops?latitude=44.45&longitude=26.07";

        send(HttpMethod.GET, path, token(first), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].shopId").value("osm:node:5"))
                .andExpect(jsonPath("$[0].name").value("Mega Image"))
                .andExpect(jsonPath("$[0].distanceMeters").value(0));

        send(HttpMethod.GET, "/api/company/map/shops?latitude=44.45", token(first), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        send(HttpMethod.GET, path, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, path, adminToken(), null).andExpect(status().isUnauthorized());
    }

    @Test
    void companyFindsAnAddress() throws Exception {
        when(nominatim.findAddress("Strada Lungă 4 Arad")).thenReturn(new ObjectMapper().readTree("""
                [{"lat":"46.17","lon":"21.31","address":{"house_number":"4","city":"Arad"}}]"""));
        String path = "/api/company/map/address?text=Strada Lungă 4 Arad";

        send(HttpMethod.GET, path, token(first), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(46.17))
                .andExpect(jsonPath("$.exact").value(true))
                .andExpect(jsonPath("$.locality").value("Arad"));

        send(HttpMethod.GET, "/api/company/map/address", token(first), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        send(HttpMethod.GET, path, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, path, adminToken(), null).andExpect(status().isUnauthorized());
    }

    @Test
    void companyComparesTheAddressWithThePlaceOnTheMap() throws Exception {
        when(nominatim.addressAt(46.17, 21.31)).thenReturn(new ObjectMapper().readTree("""
                {"boundingbox":["46.16","46.18","21.30","21.32"],
                 "address":{"house_number":"12","road":"Strada Lungă","city":"Arad"}}"""));
        String path = "/api/company/map/address-check?latitude=46.17&longitude=21.31&text=Strada Lungă 8 Arad";

        send(HttpMethod.GET, path, token(first), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.difference").value("NUMBER"))
                .andExpect(jsonPath("$.onMap").value("12"))
                .andExpect(jsonPath("$.corrected").value("Strada Lungă 12 Arad"));
        send(HttpMethod.GET, path, null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void companyAddsAStoreThatIsActiveRightAway() throws Exception {
        send(HttpMethod.POST, STORES, token(first), """
                {"name":" Colț ","address":"Str. Mare 1","latitude":44.45,"longitude":26.07,"shopId":" "}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Colț"))
                .andExpect(jsonPath("$.shopId").isEmpty())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        send(HttpMethod.GET, STORES, token(first), null).andExpect(jsonPath("$.length()").value(1));
        send(HttpMethod.GET, STORES, token(second), null).andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"address\":\"A\",\"latitude\":44,\"longitude\":26}",
            "{\"name\":\"A\\u0000\",\"address\":\"A\",\"latitude\":44,\"longitude\":26}",
            "{\"name\":\"A\",\"address\":\"A\\nB\",\"latitude\":44,\"longitude\":26}",
            "{\"name\":\"A\\ud800\",\"address\":\"A\",\"latitude\":44,\"longitude\":26}",
            "{\"name\":\"A\",\"address\":\" \",\"latitude\":44,\"longitude\":26}",
            "{\"name\":\"A\",\"address\":\"A\",\"longitude\":26}",
            "{\"name\":\"A\",\"address\":\"A\",\"latitude\":90.1,\"longitude\":26}",
            "{\"name\":\"A\",\"address\":\"A\",\"latitude\":44,\"longitude\":-180.1}",
            "{\"name\":\"A\",\"address\":\"A\",\"latitude\":44,\"longitude\":26,\"shopId\":\"osm:123\"}",
            "{\"name\":\"A\",\"address\":\"A\",\"latitude\":44,\"longitude\":26,\"shopId\":\"osm:node:0123\"}",
            "{\"name\":\"A\",\"address\":\"A\",\"latitude\":44,\"longitude\":26,\"shopId\":\"place:a b\"}"})
    void invalidStoreIsRejected(String body) throws Exception {
        send(HttpMethod.POST, STORES, token(first), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
    }

    @Test
    void anotherCompanysStoreLooksMissing() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        String path = STORES + "/" + store.id();

        send(HttpMethod.PUT, path, token(second), versioned(store, body("Furat", null))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
        send(HttpMethod.DELETE, path + "?version=0", token(second), null).andExpect(status().isNotFound());
        assertThat(stores(first)).containsExactly(store);

        send(HttpMethod.DELETE, path + "?version=0", token(first), null).andExpect(status().isNoContent());
        assertThat(stores(first)).isEmpty();
    }

    @Test
    void onlyARealChangeMakesANewVersion() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        String path = STORES + "/" + store.id();

        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț", SHOP_ID)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(store.version()));
        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț nou", "osm:node:999")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(store.version() + 1));
        assertThat(jdbcTemplate.queryForObject("SELECT active_shop_id FROM stores", String.class))
                .isEqualTo("osm:node:999");
    }

    @Test
    void aDisabledStoreStaysDisabledWhenItsCompanyChangesIt() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Nu există\"}").andExpect(status().isOk());

        send(HttpMethod.PUT, STORES + "/" + store.id(), token(first), versioned(store, body("Colț nou", SHOP_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Colț nou"))
                .andExpect(jsonPath("$.status").value("DISABLED"))
                .andExpect(jsonPath("$.disabledReason").value("Nu există"));
        assertThat(jdbcTemplate.queryForObject("SELECT active_shop_id FROM stores", String.class)).isNull();

        changeStatus(store, "{\"status\":\"ACTIVE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.store.status").value("ACTIVE"))
                .andExpect(jsonPath("$.store.disabledReason").isEmpty());
        assertThat(jdbcTemplate.queryForObject("SELECT active_shop_id FROM stores", String.class)).isEqualTo(SHOP_ID);
    }

    @Test
    void companyCannotAddTheSameMapShopTwice() throws Exception {
        add(first, "Colț", SHOP_ID);
        StoreDto other = add(first, "Alt colț", null);

        send(HttpMethod.POST, STORES, token(first), body("Copie", SHOP_ID)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_ADDED"));
        send(HttpMethod.PUT, STORES + "/" + other.id(), token(first), versioned(other, body("Copie", SHOP_ID)))
                .andExpect(status().isConflict());
    }

    @Test
    void aCompanyMayHaveSeveralStoresThatAreNotOnTheMap() {
        add(first, "Unu", null);
        add(first, "Doi", null);

        assertThat(stores(first)).extracting(StoreDto::status).containsOnly(StoreStatus.ACTIVE);
    }

    @Test
    void aMapShopBelongsToTheFirstCompanyUntilItsStoreIsDisabled() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        StoreDto rival = add(second, "Colț", null);

        send(HttpMethod.POST, STORES, token(second), body("Copie", SHOP_ID)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"));
        send(HttpMethod.PUT, STORES + "/" + rival.id(), token(second), versioned(rival, body("Colț", SHOP_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"));
        assertThat(stores(second)).containsExactly(rival);

        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Fără dovadă\"}").andExpect(status().isOk());
        send(HttpMethod.PUT, STORES + "/" + rival.id(), token(second), versioned(rival, body("Colț", SHOP_ID)))
                .andExpect(status().isOk());
        assertThat(stores(first).getFirst().disabledReason()).isEqualTo("Fără dovadă");

        changeStatus(store, "{\"status\":\"ACTIVE\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"))
                .andExpect(jsonPath("$.error").value(
                        "This map shop already belongs to A doua. Disable that store first."));
    }

    @Test
    void disabledCompanyKeepsItsMapShopUntilTheStoreIsDisabled() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);

        send(HttpMethod.POST, STORES, token(second), body("Colț", SHOP_ID)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"));
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Firmă închisă\"}").andExpect(status().isOk());
        send(HttpMethod.POST, STORES, token(second), body("Colț", SHOP_ID)).andExpect(status().isCreated());
    }

    @Test
    void aDisabledStoreMayBeLinkedToAMapShopOfAnotherCompany() throws Exception {
        StoreDto store = add(first, "Colț", null);
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Nu există\"}").andExpect(status().isOk());
        add(second, "Colț", SHOP_ID);

        send(HttpMethod.PUT, STORES + "/" + store.id(), token(first), versioned(store, body("Colț", SHOP_ID)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISABLED"));
        changeStatus(store, "{\"status\":\"ACTIVE\"}").andExpect(status().isConflict());
    }

    @Test
    void aStatusIsRequiredAndAReasonWhenAStoreIsDisabled() throws Exception {
        StoreDto store = add(first, "Colț", null);

        changeStatus(store, "{}").andExpect(status().isBadRequest());
        changeStatus(store, "{\"status\":\"APPROVED\"}").andExpect(status().isBadRequest());
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\" \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Nu\\u0000\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
        send(HttpMethod.PATCH, ADMIN_STORES + "/-1/status", adminToken(), "{\"status\":\"ACTIVE\",\"version\":0}")
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCannotChangeTheStatusOfAStoreThatChangedMeanwhile() throws Exception {
        StoreDto seen = add(first, "Colț", SHOP_ID);
        StoreDto changed = storeService.updateStore(session(first), seen.id(), 
                new SaveStoreRequestDto("Altceva", "Str. Mare 1", 44.45, 26.07, "osm:node:999", null, seen.version()));

        for (String change : List.of("{\"status\":\"ACTIVE\"}", "{\"status\":\"DISABLED\",\"reason\":\"Nu\"}")) {
            changeStatusOf(seen, seen.version(), change).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        }
        send(HttpMethod.PATCH, ADMIN_STORES + "/" + seen.id() + "/status", adminToken(), "{\"status\":\"ACTIVE\"}")
                .andExpect(status().isBadRequest());
        assertThat(stores(first)).containsExactly(changed);

        changeStatusOf(changed, changed.version(), "{\"status\":\"DISABLED\",\"reason\":\"Nu\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.store.version").value(changed.version() + 1));
    }

    @Test
    void anOldFormCannotOverwriteANewerChange() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        String path = STORES + "/" + store.id();
        send(HttpMethod.PUT, path, token(first), withVersion(store.version(), body("Prima sesiune", SHOP_ID)))
                .andExpect(status().isOk());

        send(HttpMethod.PUT, path, token(first), withVersion(store.version(), body("A doua sesiune", SHOP_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        send(HttpMethod.PUT, path, token(first), body("Fără versiune", SHOP_ID)).andExpect(status().isBadRequest());
        assertThat(stores(first).getFirst().name()).isEqualTo("Prima sesiune");
    }

    @Test
    void anOldPageCannotDeleteAStoreThatChangedMeanwhile() throws Exception {
        StoreDto seen = add(first, "Colț", SHOP_ID);
        String path = STORES + "/" + seen.id();
        send(HttpMethod.PUT, path, token(first), versioned(seen, body("Colț nou", SHOP_ID))).andExpect(status().isOk());

        send(HttpMethod.DELETE, path + "?version=" + seen.version(), token(first), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        send(HttpMethod.DELETE, path, token(first), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        assertThat(stores(first)).hasSize(1);
        send(HttpMethod.DELETE, path + "?version=" + currentVersion(seen), token(first), null)
                .andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "ACTIVE,osm:node:1,null,null", "ACTIVE,osm:node:1,osm:node:2,null", "ACTIVE,null,osm:node:1,null",
            "DISABLED,osm:node:1,osm:node:1,Nu", "DISABLED,osm:node:1,null,null", "ACTIVE,null,null,Nu"})
    void databaseRejectsAStatusThatDoesNotFitTheMapShopOrTheReason(
            String status, String shopId, String activeShopId, String reason) {
        StoreDto store = add(first, "Colț", null);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE stores SET status = ?, shop_id = ?, active_shop_id = ?, disabled_reason = ? WHERE id = ?",
                status, shopId, activeShopId, reason, store.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void adminListsStoresByStatus() throws Exception {
        StoreDto disabled = add(second, "Dezactivat", null);
        add(first, "Activ", null);
        changeStatus(disabled, "{\"status\":\"DISABLED\",\"reason\":\"Nu\"}");

        send(HttpMethod.GET, ADMIN_STORES, adminToken(), null).andExpect(jsonPath("$.length()").value(2));
        send(HttpMethod.GET, ADMIN_STORES + "?status=DISABLED", adminToken(), null)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].companyId").value(second.id()))
                .andExpect(jsonPath("$[0].companyName").value("A doua"))
                .andExpect(jsonPath("$[0].store.name").value("Dezactivat"));
        send(HttpMethod.GET, ADMIN_STORES + "?status=ALTCEVA", adminToken(), null).andExpect(status().isBadRequest());
        send(HttpMethod.GET, ADMIN_STORES, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, ADMIN_STORES, token(first), null).andExpect(status().isUnauthorized());
    }

    @Test
    void aCompanyMayAddAnyNumberOfStores() throws Exception {
        for (int number = 1; number <= 120; number++) {
            add(first, "Magazin " + number, null);
        }

        send(HttpMethod.POST, STORES, token(first), body("Încă unul", null)).andExpect(status().isCreated());
        send(HttpMethod.GET, STORES, token(first), null).andExpect(jsonPath("$.length()").value(121));
    }

    @ParameterizedTest
    @CsvSource({"osm:node:404,44.45", "place:ChIJpenny,44.45", "osm:node:123,44.46"})
    void aStoreIsLinkedOnlyToAMapShopNearItsPlace(String shopId, double latitude) throws Exception {
        StoreDto store = add(first, "Colț", null);
        String body = body("Colț", shopId).replace("44.45", String.valueOf(latitude));

        send(HttpMethod.POST, STORES, token(first), body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MAP_SHOP_NOT_NEARBY"));
        send(HttpMethod.PUT, STORES + "/" + store.id(), token(first), versioned(store, body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MAP_SHOP_NOT_NEARBY"));
        assertThat(stores(first)).containsExactly(store);
    }

    @Test
    void theMapIsReadOnlyWhenTheLinkOrThePlaceChanges() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        String path = STORES + "/" + store.id();
        when(openStreetMap.execute(anyString())).thenThrow(new ResourceAccessException("timeout"));

        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț nou", SHOP_ID))).andExpect(status().isOk());
        send(HttpMethod.PUT, path, token(first),
                versioned(store, body("Colț nou", SHOP_ID).replace("44.45", "44.4501")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SHOP_DETAILS_UNAVAILABLE"));
        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț nou", null))).andExpect(status().isOk())
                .andExpect(jsonPath("$.shopId").isEmpty());
    }

    @Test
    void aCompanyCannotDeleteADisabledStore() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        changeStatus(store, "{\"status\":\"DISABLED\",\"reason\":\"Nu există\"}").andExpect(status().isOk());

        send(HttpMethod.DELETE, STORES + "/" + store.id() + "?version=" + currentVersion(store), token(first), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_DISABLED"));
        send(HttpMethod.POST, STORES, token(first), body("Colț", SHOP_ID)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_ADDED"));
        assertThat(stores(first)).hasSize(1);
    }

    private JsonNode shopOnTheMap(String query) {
        Matcher id = Pattern.compile("node\\((\\d+)\\)\\(around:300,44\\.45").matcher(query);
        return new ObjectMapper().readTree(!id.find() || id.group(1).equals("404") ? "{\"elements\":[]}" : """
                {"elements":[{"type":"node","id":%s,"lat":44.45,"lon":26.07,
                 "tags":{"name":"Harta","shop":"convenience"}}]}""".formatted(id.group(1)));
    }

    private StoreDto add(CompanyDto company, String name, String shopId) {
        return storeService.addStore(session(company), storeRequest(name, shopId));
    }

    private List<StoreDto> stores(CompanyDto company) {
        return storeService.getStores(session(company));
    }

    private SaveStoreRequestDto storeRequest(String name, String shopId) {
        return new SaveStoreRequestDto(name, "Str. Mare 1", 44.45, 26.07, shopId, null, null);
    }

    private String body(String name, String shopId) {
        return "{\"name\":\"" + name + "\",\"address\":\"Str. Mare 1\",\"latitude\":44.45,\"longitude\":26.07"
                + (shopId == null ? "" : ",\"shopId\":\"" + shopId + "\"") + "}";
    }

    private CompanySession session(CompanyDto company) {
        CompanyAccount account = companyAccountRepository.findAdmin(company.id()).orElseThrow();
        return new CompanySession(account.getId(), account.getTokenVersion());
    }

    private String token(CompanyDto company) {
        return jwtTokenService.issueToken(companyAccountRepository.findAdmin(company.id()).orElseThrow()).token();
    }

    private String adminToken() {
        return jwtTokenService.issueToken(admin).token();
    }

    private ResultActions changeStatus(StoreDto store, String body) throws Exception {
        return changeStatusOf(store, currentVersion(store), body);
    }

    private ResultActions changeStatusOf(StoreDto store, int version, String body) throws Exception {
        return send(HttpMethod.PATCH, ADMIN_STORES + "/" + store.id() + "/status", adminToken(), withVersion(version, body));
    }

    private String versioned(StoreDto store, String body) {
        return withVersion(currentVersion(store), body);
    }

    private String withVersion(int version, String body) {
        return "{\"version\":" + version + (body.equals("{}") ? "" : ",") + body.substring(1);
    }

    private int currentVersion(StoreDto store) {
        return jdbcTemplate.queryForObject("SELECT version FROM stores WHERE id = ?", Integer.class, store.id());
    }

    private ResultActions send(HttpMethod method, String path, String token, String body) throws Exception {
        var builder = request(method, path);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(builder);
    }
}
