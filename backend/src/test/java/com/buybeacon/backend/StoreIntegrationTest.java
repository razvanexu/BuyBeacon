package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.NominatimClient;
import com.buybeacon.backend.client.OpenStreetMapOverpassClient;
import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.AppSettingsService;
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

import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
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
    private AppSettingsService appSettingsService;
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
    void companyAddsAStoreThatWaitsForApproval() throws Exception {
        send(HttpMethod.POST, STORES, token(first), """
                {"name":" Colț ","address":"Str. Mare 1","latitude":44.45,"longitude":26.07,"shopId":" "}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Colț"))
                .andExpect(jsonPath("$.shopId").isEmpty())
                .andExpect(jsonPath("$.status").value("PENDING"));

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
    void onlyARealChangeNeedsApprovalAgain() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        review(store, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());
        String path = STORES + "/" + store.id();

        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț", SHOP_ID)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        send(HttpMethod.PUT, path, token(first), versioned(store, body("Colț nou", SHOP_ID)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        assertThat(jdbcTemplate.queryForObject("SELECT approved_shop_id FROM stores", String.class)).isNull();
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
    void storesWithoutAMapShopCanAllBeApproved() throws Exception {
        for (StoreDto store : List.of(add(first, "Unu", null), add(first, "Doi", null))) {
            review(store, "{\"status\":\"APPROVED\"}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.store.status").value("APPROVED"));
        }
    }

    @Test
    void aMapShopIsApprovedForOneCompanyUntilItIsRejected() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        StoreDto rival = add(second, "Colț", SHOP_ID);
        review(store, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());

        review(rival, "{\"status\":\"APPROVED\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"));
        review(store, "{\"status\":\"REJECTED\",\"reason\":\"Fără dovadă\"}").andExpect(status().isOk());
        review(rival, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());

        assertThat(stores(first).getFirst().rejectionReason()).isEqualTo("Fără dovadă");
    }

    @Test
    void disabledCompanyKeepsItsMapShopUntilTheStoreIsRejected() throws Exception {
        StoreDto store = add(first, "Colț", SHOP_ID);
        StoreDto rival = add(second, "Colț", SHOP_ID);
        review(store, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());
        companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);

        review(rival, "{\"status\":\"APPROVED\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STORE_ALREADY_CLAIMED"))
                .andExpect(jsonPath("$.error").value(
                        "This shop is already approved for Prima (disabled). Reject that store first."));
        review(store, "{\"status\":\"REJECTED\",\"reason\":\"Firmă închisă\"}").andExpect(status().isOk());
        review(rival, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());
    }

    @Test
    void reviewNeedsAFinalStatusAndAReasonForRejection() throws Exception {
        StoreDto store = add(first, "Colț", null);

        review(store, "{}").andExpect(status().isBadRequest());
        review(store, "{\"status\":\"PENDING\"}").andExpect(status().isBadRequest());
        review(store, "{\"status\":\"REJECTED\",\"reason\":\" \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
        review(store, "{\"status\":\"REJECTED\",\"reason\":\"Nu\\u0000\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
        send(HttpMethod.PATCH, ADMIN_STORES + "/-1/status", adminToken(), "{\"status\":\"APPROVED\",\"version\":0}")
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCannotReviewDetailsThatChangedMeanwhile() throws Exception {
        StoreDto seen = add(first, "Colț", SHOP_ID);
        StoreDto changed = storeService.updateStore(session(first), seen.id(), 
                new SaveStoreRequestDto("Altceva", "Str. Mare 1", 44.45, 26.07, "osm:node:999", seen.version()));

        for (String review : List.of("{\"status\":\"APPROVED\"}", "{\"status\":\"REJECTED\",\"reason\":\"Nu\"}")) {
            reviewVersion(seen, seen.version(), review).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        }
        send(HttpMethod.PATCH, ADMIN_STORES + "/" + seen.id() + "/status", adminToken(), "{\"status\":\"APPROVED\"}")
                .andExpect(status().isBadRequest());
        assertThat(stores(first)).containsExactly(changed);

        reviewVersion(changed, changed.version(), "{\"status\":\"REJECTED\",\"reason\":\"Nu\"}")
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
        review(seen, "{\"status\":\"APPROVED\"}").andExpect(status().isOk());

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
            "APPROVED,osm:node:1,null", "APPROVED,osm:node:1,osm:node:2", "APPROVED,null,osm:node:1",
            "PENDING,osm:node:1,osm:node:1"})
    void databaseRejectsAnApprovalThatDoesNotHoldItsMapShop(String status, String shopId, String approvedShopId) {
        StoreDto store = add(first, "Colț", null);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE stores SET status = ?, shop_id = ?, approved_shop_id = ? WHERE id = ?",
                status, shopId, approvedShopId, store.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void adminListsStoresByStatus() throws Exception {
        StoreDto approved = add(first, "Aprobat", null);
        add(second, "În așteptare", null);
        review(approved, "{\"status\":\"APPROVED\"}");

        send(HttpMethod.GET, ADMIN_STORES, adminToken(), null).andExpect(jsonPath("$.length()").value(2));
        send(HttpMethod.GET, ADMIN_STORES + "?status=PENDING", adminToken(), null)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].companyId").value(second.id()))
                .andExpect(jsonPath("$[0].companyName").value("A doua"))
                .andExpect(jsonPath("$[0].store.name").value("În așteptare"));
        send(HttpMethod.GET, ADMIN_STORES + "?status=ALTCEVA", adminToken(), null).andExpect(status().isBadRequest());
        send(HttpMethod.GET, ADMIN_STORES, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, ADMIN_STORES, token(first), null).andExpect(status().isUnauthorized());
    }

    @Test
    void storeLimitComesFromTheSettings() throws Exception {
        setLimit(1);
        add(first, "Unu", null);

        send(HttpMethod.POST, STORES, token(first), body("Doi", null)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STORE_LIMIT_EXCEEDED"));
        add(second, "Unu", null);
    }

    @Test
    void longGooglePlaceIdsAreAccepted() throws Exception {
        String longest = "place:" + "A".repeat(506);
        StoreDto store = add(first, "Colț", longest);

        review(store, "{\"status\":\"APPROVED\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.store.shopId").value(longest));
        send(HttpMethod.POST, STORES, token(first), body("Prea lung", longest + "A"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORE"));
    }

    private void setLimit(int limit) {
        appSettingsService.updateSettings(admin.getId(),
                new AppSettingsDto(null, null, null, null, null, null, null, limit, null, null));
    }

    private StoreDto add(CompanyDto company, String name, String shopId) {
        return storeService.addStore(session(company), storeRequest(name, shopId));
    }

    private List<StoreDto> stores(CompanyDto company) {
        return storeService.getStores(session(company));
    }

    private SaveStoreRequestDto storeRequest(String name, String shopId) {
        return new SaveStoreRequestDto(name, "Str. Mare 1", 44.45, 26.07, shopId, null);
    }

    private String body(String name, String shopId) {
        return "{\"name\":\"" + name + "\",\"address\":\"Str. Mare 1\",\"latitude\":44.45,\"longitude\":26.07"
                + (shopId == null ? "" : ",\"shopId\":\"" + shopId + "\"") + "}";
    }

    private CompanySession session(CompanyDto company) {
        CompanyAccount account = companyAccountRepository.findByCompanyId(company.id()).orElseThrow();
        return new CompanySession(account.getId(), account.getTokenVersion());
    }

    private String token(CompanyDto company) {
        return jwtTokenService.issueToken(companyAccountRepository.findByCompanyId(company.id()).orElseThrow()).token();
    }

    private String adminToken() {
        return jwtTokenService.issueToken(admin).token();
    }

    private ResultActions review(StoreDto store, String body) throws Exception {
        return reviewVersion(store, currentVersion(store), body);
    }

    private ResultActions reviewVersion(StoreDto store, int version, String body) throws Exception {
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
