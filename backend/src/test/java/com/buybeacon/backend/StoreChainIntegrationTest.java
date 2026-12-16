package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.ChainShop;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.PhysicalStoreCandidate;
import com.buybeacon.backend.service.PhysicalStoreDiscoveryService;
import com.buybeacon.backend.service.ShopAreaCacheService;
import com.buybeacon.backend.service.ShoppingListService;
import com.buybeacon.backend.service.StoreChainService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StoreChainIntegrationTest {

    private static final double LATITUDE = 44.456;
    private static final double LONGITUDE = 26.073;
    private static final String LIDL_SEARCH =
            "{\"products\":[],\"chains\":[\"lidl\"],\"latitude\":44.456,\"longitude\":26.073}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private ShoppingListService shoppingListService;
    @Autowired
    private StoreChainService storeChainService;
    @Autowired
    private ShopAreaCacheService shopAreaCacheService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PhysicalStoreDiscoveryService physicalStoreDiscoveryService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private User ana;
    private long cheddar;

    @BeforeEach
    void setUp() {
        ana = userRepository.saveAndFlush(new User("ana@example.com", "hash", UserRole.USER, Instant.now()));
        cheddar = shoppingListService.addItem(ana.getId(), "cheddar").id();
    }

    @Test
    void chainsAreListedInAlphabeticalOrder() throws Exception {
        send(HttpMethod.GET, "/api/chains", ana, "").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("action"))
                .andExpect(jsonPath("$[*].name").value(hasItems(
                        "Lidl", "Carrefour", "Carrefour Market", "Carrefour Express", "Auchan", "MyAuchan",
                        "La Doi Pași", "CrisTim", "Issa", "KJ Center", "SuperMercato")));
        send(HttpMethod.GET, "/api/chains", null, "").andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Lidl Borşa                | supermarket | lidl",
            "PENNY                     | supermarket | penny",
            "Penny Market Brezoi       | supermarket | penny",
            "Carrefour                 | supermarket | carrefour",
            "Carrefour Market          | supermarket | carrefour-market",
            "Carrefour Express         | supermarket | carrefour-express",
            "Carrefour Express         | convenience | carrefour-express",
            "Auchan                    | supermarket | auchan",
            "My Auchan                 | convenience | my-auchan",
            "MyAuchan                  | convenience | my-auchan",
            "Mega Image                | convenience | mega-image",
            "Mega Image Shop&Go        | supermarket | shop-and-go",
            "Shop 'n Go La Barieră     | convenience | shop-and-go",
            "Profi City                | supermarket | profi",
            "LaDoiPași                 | convenience | la-doi-pasi",
            "La doi paşi               | supermarket | la-doi-pasi",
            "Anabella                  | supermarket | annabella",
            "Cris-Tim                  | butcher     | cris-tim",
            "Super Mercato             | convenience | supermercato",
            "Brico Dépôt               | doityourself | brico-depot",
            "DM Drogerie Markt         | chemist     | dm",
            "Cărturești Carusel        | books       | carturesti",
            "Pepco                     | clothes     | pepco",
            "KiK                       | clothes     | kik",
    })
    void shopNamesAreRecognised(String name, String type, String chainId) {
        assertThat(chainsOf(name, type)).containsExactly(chainId);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Carrefour                | convenience",
            "Carrefour grill          | kiosk",
            "Auchan Go                | convenience",
            "Centru de colectare IKEA | furniture",
            "Profihairshop            | cosmetics",
            "Metropol                 | supermarket",
            "Kikinjanca               | clothes",
            "Petrom & Auchan          | convenience",
            "Magazin alimentar        | convenience",
    })
    void otherShopsBelongToNoChain(String name, String type) {
        assertThat(chainsOf(name, type)).isEmpty();
    }

    @Test
    void onlyTheNearestShopsOfEachRequestedChainAreReturned() {
        List<PhysicalStoreCandidate> stores = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            stores.add(store("osm:node:" + i, "Mega Image", "supermarket"));
        }
        stores.add(store("osm:way:1", "Lidl", "supermarket"));
        givenStores("shop=supermarket", stores);

        List<ChainShop> shops =
                storeChainService.findShops(List.of("mega-image", "lidl", "missing"), LATITUDE, LONGITUDE);

        assertThat(shops).hasSize(21);
        assertThat(shops.getFirst().shop().shopId()).isEqualTo("osm:node:0");
        assertThat(shops.getLast().chainId()).isEqualTo("lidl");
        assertThat(storeChainService.findShops(List.of("lidl"), LATITUDE, LONGITUDE)).hasSize(1);
        assertThat(storeChainService.findShops(List.of("lidl"), null, null)).isEmpty();
    }

    @Test
    void theChosenChainIsSaved() throws Exception {
        chooseChain("lidl").andExpect(status().isOk())
                .andExpect(jsonPath("$.targetChain.id").value("lidl"))
                .andExpect(jsonPath("$.targetChain.name").value("Lidl"));
        reload();
        getList().andExpect(jsonPath("$[0].targetChain.id").value("lidl"))
                .andExpect(jsonPath("$[0].targetShop").value(nullValue()));

        send(HttpMethod.DELETE, targetChainPath(), ana, "").andExpect(status().isOk());
        reload();
        getList().andExpect(jsonPath("$[0].targetChain").value(nullValue()));
    }

    @Test
    void aProductHasEitherAShopOrAChain() throws Exception {
        shopAreaCacheService.save(new MapCell(0, 0), "shop=supermarket", 2750,
                List.of(store("osm:node:1", "Penny", "supermarket")));

        chooseChain("lidl");
        send(HttpMethod.PUT, "/api/me/list/" + cheddar + "/target-shop", ana, "{\"shopId\":\"osm:node:1\"}")
                .andExpect(status().isOk());
        reload();
        getList().andExpect(jsonPath("$[0].targetShop.name").value("Penny"))
                .andExpect(jsonPath("$[0].targetChain").value(nullValue()));

        chooseChain("lidl");
        reload();
        getList().andExpect(jsonPath("$[0].targetShop").value(nullValue()))
                .andExpect(jsonPath("$[0].targetChain.id").value("lidl"));

        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE shopping_list_items SET target_shop_id = 'osm:node:1', target_shop_name = 'Penny',
                    target_shop_latitude = 44, target_shop_longitude = 26 WHERE id = ?
                """, cheddar)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aWrongChainOrProductIsRefused() throws Exception {
        chooseChain("missing").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAIN_NOT_FOUND"));
        chooseChain(" ").andExpect(status().isBadRequest());
        User dan = userRepository.saveAndFlush(new User("dan@example.com", "hash", UserRole.USER, Instant.now()));
        send(HttpMethod.PUT, targetChainPath(), dan, "{\"chainId\":\"lidl\"}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        send(HttpMethod.PUT, targetChainPath(), null, "{\"chainId\":\"lidl\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void chainShopsAreFoundWithoutGooglePlaces() throws Exception {
        givenStores("shop=supermarket", List.of(
                store("osm:way:1", "Lidl", "supermarket"), store("osm:way:2", "Penny", "supermarket")));

        send(HttpMethod.POST, "/api/shops/find", ana, LIDL_SEARCH).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].storeName").value("Lidl"))
                .andExpect(jsonPath("$[0].chainId").value("lidl"))
                .andExpect(jsonPath("$[0].products").isEmpty());

        verifyNoInteractions(googlePlacesClient);
    }

    @Test
    void chainsAreOnlyForLoggedInUsers() throws Exception {
        send(HttpMethod.POST, "/api/shops/find", null, LIDL_SEARCH).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private List<String> chainsOf(String name, String type) {
        givenStores("shop=" + type, List.of(store("osm:node:1", name, type)));
        List<String> allIds = jdbcTemplate.queryForList("SELECT id FROM store_chains", String.class);
        return storeChainService.findShops(allIds, LATITUDE, LONGITUDE).stream()
                .map(ChainShop::chainId).distinct().toList();
    }

    private void givenStores(String osmTag, List<PhysicalStoreCandidate> stores) {
        when(physicalStoreDiscoveryService.findAllNearby(anyList(), anyDouble(), anyDouble())).thenReturn(List.of());
        when(physicalStoreDiscoveryService.findAllNearby(
                argThat(tags -> tags != null && tags.contains(osmTag)), anyDouble(), anyDouble())).thenReturn(stores);
    }

    private PhysicalStoreCandidate store(String id, String name, String type) {
        return new PhysicalStoreCandidate(id, name, LATITUDE, LONGITUDE, type, "openstreetmap");
    }

    private String targetChainPath() {
        return "/api/me/list/" + cheddar + "/target-chain";
    }

    private ResultActions chooseChain(String chainId) throws Exception {
        return send(HttpMethod.PUT, targetChainPath(), ana, "{\"chainId\":\"" + chainId + "\"}");
    }

    private ResultActions getList() throws Exception {
        return send(HttpMethod.GET, "/api/me/list", ana, "").andExpect(status().isOk());
    }

    private void reload() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions send(HttpMethod method, String path, User user, String body) throws Exception {
        MockHttpServletRequestBuilder request =
                request(method, path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (user != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenService.issueToken(user).token());
        }
        return mockMvc.perform(request);
    }
}
