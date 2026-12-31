package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.dto.StoreProductsDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.DiscoveredShop;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.MapShopFinder;
import com.buybeacon.backend.service.PhysicalStoreCandidate;
import com.buybeacon.backend.service.PhysicalStoreDiscoveryService;
import com.buybeacon.backend.service.ProductCategoryService;
import com.buybeacon.backend.service.ShopAreaCacheService;
import com.buybeacon.backend.service.StoreAdminService;
import com.buybeacon.backend.service.StoreProductService;
import com.buybeacon.backend.service.StoreService;
import com.buybeacon.backend.service.WebSearchService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StoreProductIntegrationTest {

    private static final String PASSWORD = "parola-buna";
    private static final String SHOP_ID = "osm:node:123";
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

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
    private StoreProductService storeProductService;
    @Autowired
    private StoreAdminService storeAdminService;
    @Autowired
    private ShopAreaCacheService shopAreaCacheService;
    @Autowired
    private PhysicalStoreDiscoveryService physicalStoreDiscoveryService;
    @Autowired
    private ProductCategoryService productCategoryService;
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
    @MockitoBean
    private MapShopFinder mapShopFinder;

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
        productCategoryService.saveExactCategory("lapte", "fb-1-9");
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of());
        when(mapShopFinder.isNear(anyString(), anyDouble(), anyDouble())).thenReturn(true);
    }

    @Test
    void uploadReplacesAllProducts() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;categorie;stoc\nPâine veche;;1").andExpect(status().isOk());

        upload(first, store, "nume;categorie;stoc\nLapte Zuzu 1L;;12\nWhiskas pui;Hrană pentru pisici;\nXyzq;;0")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products").value(3))
                .andExpect(jsonPath("$.withoutCategory", contains("Xyzq")));

        send(HttpMethod.GET, path(store), token(first), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.products[*].name", contains("Lapte Zuzu 1L", "Whiskas pui", "Xyzq")))
                .andExpect(jsonPath("$.products[0].categoryName").value("Lapte"))
                .andExpect(jsonPath("$.products[0].stock").value(12))
                .andExpect(jsonPath("$.products[0].categoryChosen").value(false))
                .andExpect(jsonPath("$.products[1].categoryChosen").value(true))
                .andExpect(jsonPath("$.products[1].categoryId").value("ap-2-2-1"))
                .andExpect(jsonPath("$.products[1].stock").isEmpty())
                .andExpect(jsonPath("$.products[2].categoryId").isEmpty());
    }

    @Test
    void theProductNameChoosesBetweenCategoriesWithTheSameName() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, """
                nume;categorie
                Ceas de perete Ikea;Ceasuri
                Ceas de mână Casio;Ceasuri
                Casio F91;Ceasuri
                Ceas de perete Jysk;aa-6-11""").andExpect(status().isOk());

        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].categoryId", contains("hg-3-17", "aa-6-11", "aa-6-11", "aa-6-11")));
    }

    @Test
    void aFileWithOnlyTheHeaderRemovesAllProductsOnlyWhenAsked() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());

        upload(first, store, "").andExpect(status().isBadRequest());
        findShops("lapte").andExpect(jsonPath("$.length()").value(1));

        upload(first, store, "nume;categorie;stoc\n;;\n\u001a").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_PRODUCT_FILE"));
        findShops("lapte").andExpect(jsonPath("$.length()").value(1));

        send(HttpMethod.PUT, uploadPath(store) + "&removeAll=true", token(first), CSV, "nume;categorie;stoc\n")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products").value(0))
                .andExpect(jsonPath("$.withoutCategory.length()").value(0));
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
        send(HttpMethod.GET, path(store), token(first), null, null).andExpect(jsonPath("$.products.length()").value(0));
    }

    @Test
    void theFileTypeSentByTheBrowserDoesNotMatter() throws Exception {
        StoreDto store = add(first, SHOP_ID);

        for (String type : List.of("application/vnd.ms-excel", "application/octet-stream")) {
            send(HttpMethod.PUT, uploadPath(store), token(first), MediaType.parseMediaType(type), "nume\nLapte")
                    .andExpect(status().isOk());
        }
        send(HttpMethod.PUT, uploadPath(store), token(first), MediaType.APPLICATION_FORM_URLENCODED, "nume\nLapte")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("text/csv")));
        send(HttpMethod.PUT, uploadPath(store), token(first), null, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_FILE"));
    }

    @Test
    void invalidRowsAreReportedAndNothingIsSaved() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;categorie;stoc\nLapte;;1").andExpect(status().isOk());

        upload(first, store, """
                nume;categorie;stoc
                Pâine;;2
                paine;Inventată;-1
                ;;3
                123;;3
                Unt;;2,5
                Zahăr;;1;4""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_ROWS"))
                .andExpect(jsonPath("$.errorCount").value(7))
                .andExpect(jsonPath("$.rows[*].row", contains(3, 3, 3, 4, 5, 6, 7)))
                .andExpect(jsonPath("$.rows[*].problem", contains("DUPLICATE_NAME", "UNKNOWN_CATEGORY",
                        "INVALID_STOCK", "INVALID_NAME", "INVALID_NAME", "INVALID_STOCK", "TOO_MANY_VALUES")));

        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].name", contains("Lapte")));
    }

    @Test
    void onlyTheFirst100InvalidRowsAreListed() throws Exception {
        upload(first, add(first, SHOP_ID), "nume;stoc" + "\nLapte;x".repeat(150))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCount").value(299))
                .andExpect(jsonPath("$.rows.length()").value(100));
    }

    @Test
    void anotherCompanysStoreLooksMissing() throws Exception {
        StoreDto store = add(first, SHOP_ID);

        upload(second, store, "nume\nLapte").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
        send(HttpMethod.GET, path(store), token(second), null, null).andExpect(status().isNotFound());
        send(HttpMethod.PUT, uploadPath(store), null, CSV, "nume\nLapte").andExpect(status().isUnauthorized());
        send(HttpMethod.PUT, uploadPath(store), jwtTokenService.issueToken(admin).token(), CSV, "nume\nLapte")
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "-,0,SOLD_HERE", "0,0,SOLD_HERE", "1,23,IN_STOCK", "1,25,SOLD_HERE", "5,23,IN_STOCK", "5,25,SOLD_HERE",
            "6,25,IN_STOCK", "6,167,IN_STOCK", "6,169,OLD_STOCK"})
    void stockIsShownUntilItIsTooOld(String stock, int hoursAgo, String availability) throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu 1L;" + (stock == null ? "" : stock)).andExpect(status().isOk());
        jdbcTemplate.update("UPDATE store_products SET updated_at = ?",
                Instant.now().minusSeconds(hoursAgo * 3600L).atOffset(ZoneOffset.UTC));

        findShops("lapte")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].storeName").value("Colț"))
                .andExpect(jsonPath("$[0].source").value("company"))
                .andExpect(jsonPath("$[0].products", contains("lapte")))
                .andExpect(jsonPath("$[0].availability.lapte").value(availability));
    }

    @Test
    void theCompanySeesTheStockAsTheAppShowsIt() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte;9\nPâine;3\nUnt;0\nOuă;").andExpect(status().isOk());

        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].availability", contains("IN_STOCK", "IN_STOCK", "SOLD_HERE", "SOLD_HERE")));
        setAge(8);
        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].availability", contains("OLD_STOCK", "SOLD_HERE", "SOLD_HERE", "SOLD_HERE")));
        setStockDays(30);
        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[0].availability").value("IN_STOCK"));
    }

    @Test
    void theDownloadedFileCanBeUploadedBackWithoutChanges() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, """
                nume;categorie;stoc
                Lapte Zuzu 1L;;12
                Lapte praf Nan;Lapte;3
                Xyzq;fb-2-6-9;5
                Ceas de perete Jysk;aa-6-11;
                "Suc ""Santal""; 1L";;0""").andExpect(status().isOk());
        String before = send(HttpMethod.GET, path(store), token(first), null, null)
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String file = download(first, store).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(file).startsWith("\uFEFFnume;categorie;stoc\r\nLapte Zuzu 1L;;12\r\nLapte praf Nan;Lapte;3\r\n")
                .contains("Xyzq;fb-2-6-9;5", "Ceas de perete Jysk;aa-6-11;");

        upload(first, store, file).andExpect(status().isOk());
        String after = send(HttpMethod.GET, path(store), token(first), null, null)
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(withoutTimes(after)).isEqualTo(withoutTimes(before));
    }

    @Test
    void aCategoryThatIsNoLongerAcceptedIsLeftOutOfTheFile() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;categorie;stoc\nXyzq;fb-2-6-9;5").andExpect(status().isOk());
        send(HttpMethod.PUT, "/api/admin/category-mappings/fb-2-6-9", jwtTokenService.issueToken(admin).token(),
                MediaType.APPLICATION_JSON, "{\"searchable\":false}").andExpect(status().isOk());

        String file = download(first, store).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(file).isEqualTo("\uFEFFnume;categorie;stoc\r\nXyzq;;5\r\n");
        upload(first, store, file).andExpect(status().isOk());
    }

    @Test
    void aListSavedAfterThePageWasOpenedIsNotReplaced() throws Exception {
        StoreDto source = add(first, null);
        StoreDto store = add(first, SHOP_ID);
        upload(first, source, "nume\nUnt").andExpect(status().isOk());
        String oldPage = uploadPath(store);
        upload(first, store, "nume;stoc\nLapte;9").andExpect(status().isOk());
        String currentPage = uploadPath(store);

        send(HttpMethod.PUT, oldPage, token(first), CSV, "nume\nPâine").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NEWER_PRODUCTS_UPLOADED"));
        send(HttpMethod.POST, oldPage.replace("?", "/copy?") + "&from=" + source.id(), token(first), null, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NEWER_PRODUCTS_UPLOADED"));
        send(HttpMethod.PUT, oldPage + "&productsUploadedAt=ieri", token(first), CSV, "nume\nPâine")
                .andExpect(status().isBadRequest());
        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].name", contains("Lapte")));

        StoreProductsDto shown = storeProductService.getProducts(session(first), store.id());
        assertThat(currentPage).endsWith("?locationVersion=" + shown.locationVersion()
                + "&productsUploadedAt=" + shown.productsUploadedAt());
        send(HttpMethod.PUT, currentPage, token(first), CSV, "nume\nPâine").andExpect(status().isOk());
    }

    @Test
    void aStoreWithoutProductsHasAFileWithOnlyTheColumns() throws Exception {
        StoreDto store = add(first, null);

        download(first, store).andExpect(content().string("\uFEFFnume;categorie;stoc\r\n"));
        download(second, store).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
        send(HttpMethod.GET, path(store) + "/file", null, null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void aStoreShowsWhenItsProductsWereUploaded() throws Exception {
        StoreDto store = add(first, null);
        assertThat(store.productsUploadedAt()).isNull();
        assertThat(store.hasProducts()).isFalse();

        Instant before = Instant.now().minusSeconds(1);
        upload(first, store, "nume\nLapte").andExpect(status().isOk());
        entityManager.clear();
        assertThat(storeService.getStores(session(first)).getFirst().productsUploadedAt())
                .isBetween(before, Instant.now().plusSeconds(1));
        assertThat(storeService.getStores(session(first)).getFirst().hasProducts()).isTrue();

        send(HttpMethod.PUT, uploadPath(store) + "&removeAll=true", token(first), CSV, "nume").andExpect(status().isOk());
        entityManager.clear();
        assertThat(storeService.getStores(session(first)).getFirst().hasProducts()).isFalse();
    }

    @Test
    void theProductsOfAnotherStoreAreCopiedWithoutItsStock() throws Exception {
        StoreDto source = add(first, null);
        StoreDto target = add(first, SHOP_ID);
        upload(first, source, "nume;categorie;stoc\nWhiskas pui;Hrană pentru pisici;7\nLapte Zuzu 1L;;12\nXyzq;;3")
                .andExpect(status().isOk());
        upload(first, target, "nume;stoc\nPâine veche;4").andExpect(status().isOk());

        copy(first, target, source).andExpect(status().isOk())
                .andExpect(jsonPath("$.products").value(3))
                .andExpect(jsonPath("$.withoutCategory", contains("Xyzq")));

        send(HttpMethod.GET, path(target), token(first), null, null)
                .andExpect(jsonPath("$.products[*].name", contains("Whiskas pui", "Lapte Zuzu 1L", "Xyzq")))
                .andExpect(jsonPath("$.products[*].categoryChosen", contains(true, false, false)))
                .andExpect(jsonPath("$.products[0].categoryId").value("ap-2-2-1"))
                .andExpect(jsonPath("$.products[0].stock").isEmpty())
                .andExpect(jsonPath("$.products[1].stock").isEmpty());
        send(HttpMethod.GET, path(source), token(first), null, null)
                .andExpect(jsonPath("$.products[*].stock", contains(7, 12, 3)));
        findShops("lapte")
                .andExpect(jsonPath("$[?(@.shopId == '" + SHOP_ID + "')].availability.lapte", contains("SOLD_HERE")));
    }

    @Test
    void copiedProductsMakeAMovedStoreVisibleAgain() throws Exception {
        StoreDto source = add(first, null);
        StoreDto target = add(first, SHOP_ID);
        upload(first, source, "nume\nLapte").andExpect(status().isOk());
        upload(first, target, "nume\nLapte").andExpect(status().isOk());
        StoreDto moved = storeService.updateStore(session(first), target.id(),
                new SaveStoreRequestDto("Colț", "Str. Mare 2", 44.45, 26.07, SHOP_ID, null, target.version()));
        assertThat(moved.productsOutdated()).isTrue();

        send(HttpMethod.POST, path(target) + "/copy?locationVersion=" + target.locationVersion() + "&from=" + source.id(),
                token(first), null, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        copy(first, target, source).andExpect(status().isOk());
        entityManager.clear();
        assertThat(storeService.getStores(session(first)).get(1).productsOutdated()).isFalse();
    }

    @Test
    void onlyProductsOfTheSameCompanyAreCopied() throws Exception {
        StoreDto store = add(first, null);
        StoreDto empty = add(first, SHOP_ID);
        StoreDto other = add(second, null);
        upload(first, store, "nume;stoc\nLapte;9").andExpect(status().isOk());
        upload(second, other, "nume\nPâine").andExpect(status().isOk());

        copy(first, store, other).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
        copy(first, other, store).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
        copy(first, store, empty).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_PRODUCTS_TO_COPY"));
        copy(first, store, store).andExpect(status().isBadRequest());
        send(HttpMethod.POST, path(store) + "/copy?from=" + empty.id(), token(first), null, null)
                .andExpect(status().isBadRequest());
        send(HttpMethod.POST, path(store) + "/copy?locationVersion=0", token(first), null, null)
                .andExpect(status().isBadRequest());
        send(HttpMethod.POST, path(store) + "/copy?locationVersion=0&from=" + empty.id(), null, null, null)
                .andExpect(status().isUnauthorized());

        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products[*].name", contains("Lapte")))
                .andExpect(jsonPath("$.products[0].stock").value(9));
    }

    @Test
    void theBestMatchingProductDecides() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu;0\nLapte Napolact;9\nLapte Olympus;").andExpect(status().isOk());

        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));

        setAge(8);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("OLD_STOCK"));
    }

    @Test
    void aCompanyMayHaveItsOwnStockLimit() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu;9\nPâine;3").andExpect(status().isOk());

        setStockDays(30);
        setAge(29);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
        findShops("paine").andExpect(jsonPath("$[0].availability.paine").value("SOLD_HERE"));
        setAge(31);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("OLD_STOCK"));

        setStockDays(3);
        setAge(4);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("OLD_STOCK"));
        setStockDays(0);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
    }

    @Test
    void theStockOfNearbyStoresIsReadWithoutSearchingTheMap() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu 1L;9\nPâine;0").andExpect(status().isOk());

        findStock("[\"lapte 1L\",\"paine\",\"unt\"]", "[]", ",\"latitude\":44.4501,\"longitude\":26.0701")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].shopId").value(SHOP_ID))
                .andExpect(jsonPath("$[0].storeName").value("Colț"))
                .andExpect(jsonPath("$[0].source").value("company"))
                .andExpect(jsonPath("$[0].products", containsInAnyOrder("lapte 1L", "paine")))
                .andExpect(jsonPath("$[0].availability['lapte 1L']").value("IN_STOCK"))
                .andExpect(jsonPath("$[0].availability.paine").value("SOLD_HERE"));
        findStock("[\"unt\"]", "[]", ",\"latitude\":44.4501,\"longitude\":26.0701")
                .andExpect(jsonPath("$.length()").value(0));
        verify(webSearchService, never()).findShopLocations(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"latitude\":45.65,\"longitude\":25.60"})
    void aChosenStoreIsReadAtAnyDistance(String place) throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());

        findStock("[\"lapte\"]", "[]", place).andExpect(jsonPath("$.length()").value(0));
        for (String shopId : List.of(SHOP_ID, "store:" + store.id())) {
            findStock("[\"lapte\"]", "[\"" + shopId + "\"]", place)
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].shopId").value(SHOP_ID))
                    .andExpect(jsonPath("$[0].companyStoreId").value("store:" + store.id()))
                    .andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
        }
        findStock("[\"unt\"]", "[\"" + SHOP_ID + "\"]", place)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].products.length()").value(0))
                .andExpect(jsonPath("$[0].availability.length()").value(0));
        for (String unknown : List.of("osm:node:5", "store:999999999", "\\u0000", "lapte", "store:" + "9".repeat(400))) {
            findStock("[\"lapte\"]", "[\"" + unknown + "\"]", place).andExpect(jsonPath("$.length()").value(0));
        }
    }

    @Test
    void aChosenStoreThatIsNotPublicShowsNothing() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        String chosen = "[\"" + SHOP_ID + "\"]";
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(1));

        remove(store, "STORE_DISABLED");
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(0));
        activate(store);
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(1));
        change(store, "Colț", "Str. Mare 2", 44.45, SHOP_ID);
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aChosenStoreWithAnEmptiedListSellsNothing() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        String chosen = "[\"" + SHOP_ID + "\"]";
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(0));
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$[0].products", contains("lapte")));

        send(HttpMethod.PUT, uploadPath(store) + "&removeAll=true", token(first), CSV, "nume;stoc\n")
                .andExpect(status().isOk());

        findStock("[\"lapte\"]", chosen, "").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].shopId").value(SHOP_ID))
                .andExpect(jsonPath("$[0].products.length()").value(0));
        findStock("[\"lapte\"]", "[]", ",\"latitude\":44.4501,\"longitude\":26.0701")
                .andExpect(jsonPath("$.length()").value(0));
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void atMostTenChosenStoresAreReadAtOnce() throws Exception {
        List<String> products = new ArrayList<>(List.of("\"lapte\""));
        List<String> shopIds = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            CompanyDto company = i % 2 == 0 ? first : second;
            StoreDto store = add(company, "osm:node:" + (1000 + i));
            upload(company, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
            products.add("\"produs " + i + "\"");
            shopIds.add("\"osm:node:" + (1000 + i) + "\"");
        }

        send(HttpMethod.POST, "/api/shops/stock", jwtTokenService.issueToken(admin).token(), MediaType.APPLICATION_JSON,
                "{\"products\":" + products + ",\"shopIds\":" + shopIds + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[9].availability.lapte").value("IN_STOCK"));
    }

    @Test
    void aStockRequestHasAtMostOneChosenShopPerProduct() throws Exception {
        send(HttpMethod.POST, "/api/shops/stock", null, MediaType.APPLICATION_JSON,
                "{\"products\":[\"lapte\"],\"shopIds\":[\"osm:node:1\",\"osm:node:2\"]}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapShopKeepsItsCategoryMatchesAndGetsTheCompanyProducts() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of(
                new DiscoveredShop("Colțul din hartă", 44.45, 26.07, SHOP_ID),
                new DiscoveredShop("Penny", 44.451, 26.071, "osm:node:5")));

        send(HttpMethod.POST, "/api/shops/find", null, MediaType.APPLICATION_JSON,
                "{\"products\":[\"lapte\",\"paine\"],\"latitude\":44.45,\"longitude\":26.07}")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].storeName").value("Colțul din hartă"))
                .andExpect(jsonPath("$[0].source").value("openstreetmap"))
                .andExpect(jsonPath("$[0].products", contains("lapte", "paine")))
                .andExpect(jsonPath("$[0].availability.length()").value(1))
                .andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"))
                .andExpect(jsonPath("$[1].availability.length()").value(0));
    }

    @Test
    void onlyActiveNearbyStoresOfEnabledCompaniesAreShown() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        findShops("lapte").andExpect(jsonPath("$.length()").value(1));

        remove(store, "STORE_DISABLED");
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
        activate(store);
        findShops("lapte").andExpect(jsonPath("$.length()").value(1));
        findShops("paine").andExpect(jsonPath("$.length()").value(0));
        send(HttpMethod.POST, "/api/shops/find", null, MediaType.APPLICATION_JSON,
                "{\"products\":[\"lapte\"],\"latitude\":44.45,\"longitude\":26.10}")
                .andExpect(jsonPath("$.length()").value(0));
        send(HttpMethod.POST, "/api/shops/find", null, MediaType.APPLICATION_JSON, "{\"products\":[\"lapte\"]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aBroadSavedCategoryDoesNotHideTheProduct() throws Exception {
        productCategoryService.saveCategory("detergent", "supermarket");
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nDetergent lichid Persil 2L;9").andExpect(status().isOk());

        findShops("detergent").andExpect(jsonPath("$[0].availability.detergent").value("IN_STOCK"));
    }

    @Test
    void aMainCategoryFromAnotherDomainIsKept() throws Exception {
        productCategoryService.saveCategory("lapte", "pet_store");
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu 1L;9").andExpect(status().isOk());

        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anExactCategoryNameNeedsNoSavedCategory() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;categorie\nWhiskas pui;Hrană pentru pisici").andExpect(status().isOk());

        findShops("hrana pentru pisici")
                .andExpect(jsonPath("$[0].availability['hrana pentru pisici']").value("SOLD_HERE"));
        findShops("hrana pentru caini").andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"osm:node:987654321", "place:ChIJfirma"})
    void aCompanyStoreCanBeChosenWithoutAskingTheMapSource(String shopId) throws Exception {
        jdbcTemplate.update("UPDATE app_settings SET setting_value = 'false' WHERE setting_key = 'places.enabled'");
        add(first, shopId);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        Long item = jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class);

        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"" + shopId + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.shopId").value(shopId))
                .andExpect(jsonPath("$.targetShop.name").value("Colț"));
        verifyNoInteractions(googlePlacesClient);
    }

    @Test
    void aStoreThatIsNotOnTheMapCanBeChosenByItsOwnId() throws Exception {
        StoreDto store = add(first, null);
        String shopId = "store:" + store.id();
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        String target = "/api/me/list/" + jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class)
                + "/target-shop";
        String choice = "{\"shopId\":\"" + shopId + "\"}";
        remove(store, "STORE_DISABLED");
        send(HttpMethod.PUT, target, token, MediaType.APPLICATION_JSON, choice).andExpect(status().isNotFound());

        activate(store);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        findShops("lapte").andExpect(jsonPath("$[0].shopId").value(shopId));
        send(HttpMethod.PUT, target, token, MediaType.APPLICATION_JSON, choice).andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.shopId").value(shopId))
                .andExpect(jsonPath("$.targetShop.latitude").value(44.45));

        send(HttpMethod.DELETE, target, token, null, null).andExpect(status().isOk());
        companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);
        for (String unknown : List.of(shopId, "store:", "store:0", "store:abc", "store:9999999999999999999")) {
            send(HttpMethod.PUT, target, token, MediaType.APPLICATION_JSON, "{\"shopId\":\"" + unknown + "\"}")
                    .andExpect(status().isNotFound());
        }
        verifyNoInteractions(googlePlacesClient);
    }

    @Test
    void theOwnIdOfAStoreStillWorksAfterItIsLinkedToTheMap() throws Exception {
        StoreDto store = add(first, null);
        change(store, "Colț", "Str. Mare 1", 44.45, SHOP_ID);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        Long item = jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class);

        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"store:" + store.id() + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.shopId").value(SHOP_ID));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "Str. Mică 2,44.45,osm:node:123", "Str. Mare 1,44.4505,osm:node:123", "Str. Mare 1,44.45,osm:node:999"})
    void productsOfAMovedStoreAreHiddenUntilTheNextUpload(String address, double latitude, String shopId)
            throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());
        send(HttpMethod.GET, "/api/company/stores", token(first), null, null)
                .andExpect(jsonPath("$[0].productsOutdated").value(false));

        change(store, "Colț", address, latitude, shopId);
        findShops("lapte").andExpect(jsonPath("$.length()").value(0));
        send(HttpMethod.GET, "/api/company/stores", token(first), null, null)
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].productsOutdated").value(true));
        send(HttpMethod.GET, path(store), token(first), null, null).andExpect(jsonPath("$.products.length()").value(1));

        upload(first, store, "nume;stoc\nLapte Napolact;9").andExpect(status().isOk());
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
        send(HttpMethod.GET, "/api/company/stores", token(first), null, null)
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].productsOutdated").value(false));
    }

    @Test
    void productsDoNotMoveToAnotherMapShopThroughAnUnlinkedStore() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());

        for (String shopId : Arrays.asList(null, "osm:node:987", null, SHOP_ID)) {
            change(store, "Colț", "Str. Mare 1", 44.45, shopId);
            findShops("lapte").andExpect(jsonPath("$.length()").value(0));
        }
    }

    @Test
    void anUploadNeedsTheLocationTheCompanyHasSeen() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        change(store, "Colț", "Str. Mică 2", 44.46, SHOP_ID);

        send(HttpMethod.PUT, path(store) + "?locationVersion=" + store.locationVersion(), token(first), CSV,
                "nume\nLapte").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STORE_CHANGED"));
        send(HttpMethod.PUT, path(store), token(first), CSV, "nume\nLapte").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        send(HttpMethod.GET, path(store), token(first), null, null).andExpect(jsonPath("$.products.length()").value(0));
        upload(first, store, "nume\nLapte").andExpect(status().isOk());
    }

    @Test
    void aSavedTargetShopFollowsTheStoreWhenItIsChanged() throws Exception {
        StoreDto store = add(first, null);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        String ownId = "store:" + store.id();
        for (String product : List.of("lapte", "paine")) {
            send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"" + product + "\"}");
        }
        List<Long> items = jdbcTemplate.queryForList("SELECT id FROM shopping_list_items ORDER BY id", Long.class);
        String choice = "{\"shopId\":\"" + ownId + "\"}";
        send(HttpMethod.PUT, "/api/me/list/" + items.getFirst() + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(status().isOk());

        change(store, "Colț", "Str. Mică 2", 44.46, null);
        entityManager.clear();
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value(ownId))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.46));

        change(store, "Colț", "Str. Mică 2", 44.46, SHOP_ID);
        entityManager.clear();
        send(HttpMethod.PUT, "/api/me/list/" + items.getLast() + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(status().isOk());
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[*].targetShop.shopId", contains(SHOP_ID, SHOP_ID)));
    }

    @Test
    void aChosenMapShopFollowsTheStoreWhenItMoves() throws Exception {
        String shopId = "place:ChIJfirma";
        StoreDto store = add(first, shopId);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        Long item = jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class);
        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"" + shopId + "\"}").andExpect(status().isOk());

        change(store, "Colț", "Str. Mică 2", 44.46, shopId);
        entityManager.clear();

        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value(shopId))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.46));
    }

    @Test
    void theChosenCompanyStoreIsKeptWhenItsMapLinkIsCorrected() throws Exception {
        when(googlePlacesClient.findPlace("penny")).thenReturn(Optional.of(new Place("penny", "Penny", 44.4, 26.0)));
        StoreDto store = add(first, null);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        for (String product : List.of("lapte", "paine")) {
            send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"" + product + "\"}");
        }
        List<Long> items = jdbcTemplate.queryForList("SELECT id FROM shopping_list_items ORDER BY id", Long.class);
        List<String> shopIds = List.of("store:" + store.id(), "place:penny");
        for (int i = 0; i < 2; i++) {
            send(HttpMethod.PUT, "/api/me/list/" + items.get(i) + "/target-shop", token, MediaType.APPLICATION_JSON,
                    "{\"shopId\":\"" + shopIds.get(i) + "\"}").andExpect(status().isOk());
        }

        change(store, "Colț", "Str. Mare 1", 44.45, "place:penny");
        change(store, "Colț", "Str. Mare 1", 44.45, SHOP_ID);
        entityManager.clear();

        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value(SHOP_ID))
                .andExpect(jsonPath("$[1].targetShop.shopId").value("place:penny"))
                .andExpect(jsonPath("$[1].targetShop.name").value("Penny"))
                .andExpect(jsonPath("$[1].targetShop.latitude").value(44.4));

        storeService.deleteStore(session(first), store.id(), storeService.getStores(session(first)).getFirst().version());
        entityManager.flush();
        entityManager.clear();
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value(SHOP_ID));
    }

    @ParameterizedTest
    @CsvSource({"osm:node:123,STORE_DISABLED,Harta", "osm:node:123,COMPANY_DISABLED,Harta", "osm:node:123,DELETED,Harta",
            "place:harta,STORE_DISABLED,Harta", "place:harta,COMPANY_DISABLED,Harta", "place:harta,DELETED,Harta",
            "osm:node:123,RENAMED,Alt nume", "place:harta,RENAMED,Alt nume",
            "osm:node:999,STORE_DISABLED,Colț", "place:disparut,COMPANY_DISABLED,Colț"})
    void aShopIsReadFromTheMapWhenItsStoreIsNoLongerShown(String shopId, String change, String name)
            throws Exception {
        shopAreaCacheService.save(new MapCell(0, 0), "shop=supermarket", 2750, List.of(
                new PhysicalStoreCandidate("osm:node:123", "Harta", 44.4, 26.0, "supermarket", "openstreetmap")));
        when(googlePlacesClient.findPlace("harta")).thenReturn(Optional.of(new Place("harta", "Harta", 44.4, 26.0)));
        StoreDto store = add(first, shopId);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        for (String product : List.of("lapte", "paine")) {
            send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"" + product + "\"}");
        }
        List<Long> items = jdbcTemplate.queryForList("SELECT id FROM shopping_list_items ORDER BY id", Long.class);
        String choice = "{\"shopId\":\"" + shopId + "\"}";
        send(HttpMethod.PUT, "/api/me/list/" + items.getFirst() + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(jsonPath("$.targetShop.name").value("Colț"));

        if (change.equals("RENAMED")) {
            change(store, "Alt nume", "Str. Mică 2", 44.46, shopId);
        } else {
            remove(store, change);
        }

        send(HttpMethod.PUT, "/api/me/list/" + items.getLast() + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.shopId").value(shopId))
                .andExpect(jsonPath("$.targetShop.name").value(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DELETED", "STORE_DISABLED", "COMPANY_DISABLED"})
    void aStoreThatIsNotOnTheMapLeavesTheListsWhenItIsNoLongerShown(String change) throws Exception {
        StoreDto store = add(first, null);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        Long item = jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class);
        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"store:" + store.id() + "\"}").andExpect(status().isOk());

        remove(store, change);

        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].name").value("lapte"))
                .andExpect(jsonPath("$[0].targetShop").isEmpty());
        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"store:" + store.id() + "\"}").andExpect(status().isNotFound());
    }

    @Test
    void onlyProductsChosenAfterTheStoreWasAddedFollowIt() throws Exception {
        String shopId = "place:penny";
        when(googlePlacesClient.findPlace("penny")).thenReturn(Optional.of(new Place("penny", "Penny", 44.4, 26.0)));
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        for (String product : List.of("lapte", "paine", "unt")) {
            send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"" + product + "\"}");
        }
        List<Long> items = jdbcTemplate.queryForList("SELECT id FROM shopping_list_items ORDER BY id", Long.class);
        String choice = "{\"shopId\":\"" + shopId + "\"}";
        send(HttpMethod.PUT, "/api/me/list/" + items.get(0) + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(jsonPath("$.targetShop.name").value("Penny"));
        StoreDto store = add(first, shopId);
        send(HttpMethod.PUT, "/api/me/list/" + items.get(1) + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(jsonPath("$.targetShop.name").value("Colț"));
        change(store, "Colț", "Str. Mică 2", 44.46, shopId);
        send(HttpMethod.PUT, "/api/me/list/" + items.get(2) + "/target-shop", token, MediaType.APPLICATION_JSON,
                choice).andExpect(jsonPath("$.targetShop.name").value("Colț"));

        entityManager.flush();
        entityManager.clear();
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[*].targetShop.latitude", contains(44.4, 44.46, 44.46)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"me", "me-1"})
    void aProductSavedInAMainCategoryIsFoundByItsExactCategory(String mainCategory) throws Exception {
        productCategoryService.saveExactCategory("carti audio", mainCategory);
        StoreDto store = add(first, null);
        upload(first, store, "nume;categorie;stoc\nHarry Potter;Cărți audio;9").andExpect(status().isOk());

        findShops("carti audio").andExpect(jsonPath("$[0].availability['carti audio']").value("IN_STOCK"));
    }

    @Test
    void aChosenShopFollowsADisabledStoreOnlyAfterItIsActiveAgain() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        String token = jwtTokenService.issueToken(
                accountService.create("ana@example.com", PASSWORD, UserRole.USER)).token();
        send(HttpMethod.POST, "/api/me/list", token, MediaType.APPLICATION_JSON, "{\"name\":\"lapte\"}");
        Long item = jdbcTemplate.queryForObject("SELECT id FROM shopping_list_items", Long.class);
        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", token, MediaType.APPLICATION_JSON,
                "{\"shopId\":\"" + SHOP_ID + "\"}").andExpect(status().isOk());
        remove(store, "STORE_DISABLED");

        assertThat(change(store, "Colț", "Str. Mică 2", 44.46, null).status()).isEqualTo(StoreStatus.DISABLED);
        entityManager.clear();
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value(SHOP_ID))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.45));

        activate(store);
        entityManager.clear();
        send(HttpMethod.GET, "/api/me/list", token, null, null)
                .andExpect(jsonPath("$[0].targetShop.shopId").value("store:" + store.id()))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.46));
    }

    @Test
    void theStoreIsShownAtItsOwnPlaceEvenIfTheMapIsBehind() throws Exception {
        StoreDto store = add(first, SHOP_ID);
        upload(first, store, "nume;stoc\nUlei de floarea soarelui 1L;9").andExpect(status().isOk());
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of(
                new DiscoveredShop("Colțul din hartă", 44.443, 26.07, SHOP_ID)));

        findShops("ulei").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].storeName").value("Colțul din hartă"))
                .andExpect(jsonPath("$[0].latitude").value(44.45))
                .andExpect(jsonPath("$[0].availability.ulei").value("IN_STOCK"));
        saveOnMap(44.443, 44.45);
        assertThat(mapLatitudes(44.45)).containsExactly(44.45);

        remove(store, "COMPANY_DISABLED");
        assertThat(mapLatitudes(44.45)).containsExactly(44.443);
    }

    @Test
    void aStoreFarFromItsMapPlaceIsNotShownAsNearby() {
        saveOnMap(44.651, 44.65);
        assertThat(mapLatitudes(44.65)).containsExactly(44.651);

        add(first, SHOP_ID);
        assertThat(mapLatitudes(44.65)).isEmpty();
    }

    @Test
    void aVeryLongProductNameIsIgnoredInCompanyLists() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());

        send(HttpMethod.POST, "/api/shops/find", null, MediaType.APPLICATION_JSON,
                "{\"products\":[\"lapte\",\"lapte fara a" + ",".repeat(200_000) + "\"],\"latitude\":44.45,\"longitude\":26.07}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].products", contains("lapte")));
    }

    @Test
    void productsStayWhenTheStoreIsOnlyRenamedOrLinkedToTheMap() throws Exception {
        StoreDto store = add(first, null);
        upload(first, store, "nume;stoc\nLapte Zuzu;9").andExpect(status().isOk());

        change(store, "Colț nou", "Str. Mare 1", 44.45, null);
        findShops("lapte").andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
        change(store, "Colț nou", "Str. Mare 1", 44.45, SHOP_ID);
        findShops("lapte").andExpect(jsonPath("$[0].shopId").value(SHOP_ID))
                .andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
    }

    @Test
    void spacesAroundTheValuesDoNotMatter() throws Exception {
        StoreDto store = add(first, SHOP_ID);

        upload(first, store, "\u00a0nume ;categorie; stoc\u00a0\n\u00a0Whiskas\u00a0pui ;\u00a0Hrană pentru pisici\u00a0;\u00a012\u00a0\n\u00a0;;\u202f")
                .andExpect(status().isOk());
        send(HttpMethod.GET, path(store), token(first), null, null)
                .andExpect(jsonPath("$.products.length()").value(1))
                .andExpect(jsonPath("$.products[0].name").value("Whiskas pui"))
                .andExpect(jsonPath("$.products[0].categoryId").value("ap-2-2-1"))
                .andExpect(jsonPath("$.products[0].stock").value(12));
    }

    @Test
    void aCompanyCannotLinkAStoreToALocalId() throws Exception {
        send(HttpMethod.POST, "/api/company/stores", token(first), MediaType.APPLICATION_JSON, """
                {"name":"A","address":"B","latitude":44.45,"longitude":26.07,"shopId":"store:7"}""")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_STORE"));
    }

    private void setAge(int days) {
        jdbcTemplate.update("UPDATE store_products SET updated_at = ?",
                Instant.now().minus(Duration.ofDays(days)).atOffset(ZoneOffset.UTC));
    }

    private void setStockDays(int days) {
        companyAdminService.updateCompany(admin.getId(), first.id(), null, null, null, days);
        entityManager.flush();
    }

    private ResultActions findStock(String products, String shopIds, String place) throws Exception {
        return send(HttpMethod.POST, "/api/shops/stock", null, MediaType.APPLICATION_JSON,
                "{\"products\":" + products + ",\"shopIds\":" + shopIds + place + "}")
                .andExpect(status().isOk());
    }

    private void saveOnMap(double shopLatitude, double userLatitude) {
        shopAreaCacheService.save(MapCell.of(userLatitude, 26.07), "shop=convenience", 2750,
                List.of(new PhysicalStoreCandidate(
                        SHOP_ID, "Colțul din hartă", shopLatitude, 26.07, "convenience", "openstreetmap")));
    }

    private List<Double> mapLatitudes(double userLatitude) {
        return physicalStoreDiscoveryService.findNearby(List.of("shop=convenience"), userLatitude, 26.07).stream()
                .map(PhysicalStoreCandidate::latitude).toList();
    }

    private StoreDto add(CompanyDto company, String shopId) {
        return storeService.addStore(session(company),
                new SaveStoreRequestDto("Colț", "Str. Mare 1", 44.45, 26.07, shopId, null, null));
    }

    private StoreDto change(StoreDto store, String name, String address, double latitude, String shopId) {
        CompanySession session = session(first);
        int version = storeService.getStores(session).getFirst().version();
        return storeService.updateStore(session, store.id(),
                new SaveStoreRequestDto(name, address, latitude, 26.07, shopId, null, version));
    }

    private void remove(StoreDto store, String change) {
        int version = storeService.getStores(session(first)).getFirst().version();
        switch (change) {
            case "STORE_DISABLED" -> storeAdminService.changeStatus(
                    admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", version);
            case "COMPANY_DISABLED" -> companyAdminService.updateCompany(admin.getId(), first.id(), null, false, null, null);
            default -> storeService.deleteStore(session(first), store.id(), version);
        }
        entityManager.flush();
        entityManager.clear();
    }

    private void activate(StoreDto store) {
        int version = storeService.getStores(session(first)).getFirst().version();
        storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.ACTIVE, null, version);
        entityManager.flush();
    }

    private ResultActions upload(CompanyDto company, StoreDto store, String file) throws Exception {
        return send(HttpMethod.PUT, uploadPath(store), token(company), CSV, file);
    }

    private ResultActions download(CompanyDto company, StoreDto store) throws Exception {
        return send(HttpMethod.GET, path(store) + "/file", token(company), null, null);
    }

    private String withoutTimes(String products) {
        return products.replaceAll("\"(updatedAt|productsUploadedAt)\":\"[^\"]*\"", "");
    }

    private ResultActions copy(CompanyDto company, StoreDto target, StoreDto source) throws Exception {
        return send(HttpMethod.POST, uploadPath(target).replace("?", "/copy?") + "&from=" + source.id(),
                token(company), null, null);
    }

    private ResultActions findShops(String product) throws Exception {
        return send(HttpMethod.POST, "/api/shops/find", null, MediaType.APPLICATION_JSON,
                "{\"products\":[\"" + product + "\"],\"latitude\":44.4501,\"longitude\":26.0701}")
                .andExpect(status().isOk());
    }

    private String path(StoreDto store) {
        return "/api/company/stores/" + store.id() + "/products";
    }

    private String uploadPath(StoreDto store) {
        return jdbcTemplate.queryForObject("SELECT location_version, products_uploaded_at FROM stores WHERE id = ?",
                (row, number) -> {
                    OffsetDateTime uploadedAt = row.getObject("products_uploaded_at", OffsetDateTime.class);
                    return path(store) + "?locationVersion=" + row.getInt("location_version")
                            + (uploadedAt == null ? "" : "&productsUploadedAt=" + uploadedAt.toInstant());
                }, store.id());
    }

    private CompanySession session(CompanyDto company) {
        CompanyAccount account = companyAccountRepository.findAdmin(company.id()).orElseThrow();
        return new CompanySession(account.getId(), account.getTokenVersion());
    }

    private String token(CompanyDto company) {
        return jwtTokenService.issueToken(companyAccountRepository.findAdmin(company.id()).orElseThrow()).token();
    }

    private ResultActions send(HttpMethod method, String path, String token, MediaType type, String body)
            throws Exception {
        var builder = request(method, path);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(type).content(body.getBytes(StandardCharsets.UTF_8));
        }
        return mockMvc.perform(builder);
    }
}
