package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.MapCell;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.DiscoveredShop;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.PhysicalStoreCandidate;
import com.buybeacon.backend.service.PlacesUsageService;
import com.buybeacon.backend.service.ShopAreaCacheService;
import com.buybeacon.backend.service.ShoppingListService;
import com.buybeacon.backend.service.WebSearchService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TargetShopIntegrationTest {

    private static final String MEGA = "osm:node:1";
    private static final String FROO = "osm:way:2";
    private static final String PENNY = "place:ChIJpenny";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private ShoppingListService shoppingListService;
    @Autowired
    private ShopAreaCacheService shopAreaCacheService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;
    @MockitoBean
    private PlacesUsageService placesUsageService;

    private User ana;
    private long milk;

    @BeforeEach
    void setUp() {
        ana = saveUser("ana@example.com");
        milk = shoppingListService.addItem(ana.getId(), "lapte").id();
        saveShops(0, store(MEGA, "Mega Image"), store(FROO, "Froo"));
    }

    @Test
    void theChosenShopIsSavedWithItsDetails() throws Exception {
        choose(ana, milk, MEGA).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("lapte"))
                .andExpect(jsonPath("$.targetShop.shopId").value(MEGA));

        reload();
        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(MEGA))
                .andExpect(jsonPath("$[0].targetShop.name").value("Mega Image"))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.456))
                .andExpect(jsonPath("$[0].targetShop.longitude").value(26.073));
    }

    @Test
    void theShopCanBeChangedAndRemoved() throws Exception {
        choose(ana, milk, MEGA);
        choose(ana, milk, FROO).andExpect(jsonPath("$.targetShop.name").value("Froo"));

        clear(ana, milk).andExpect(status().isOk()).andExpect(jsonPath("$.targetShop").value(nullValue()));
        clear(ana, milk).andExpect(status().isOk());

        reload();
        getList().andExpect(jsonPath("$[0].targetShop").value(nullValue()));
    }

    @Test
    void theChosenShopStaysAfterItsAreaIsDeleted() throws Exception {
        choose(ana, milk, MEGA);
        reload();
        jdbcTemplate.update("DELETE FROM cached_shops");
        jdbcTemplate.update("DELETE FROM shop_area_cache");

        getList().andExpect(jsonPath("$[0].targetShop.name").value("Mega Image"));
        choose(ana, milk, MEGA).andExpect(status().isOk());
        choose(ana, milk, FROO).andExpect(status().isNotFound());
        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(MEGA));
    }

    @Test
    void aShopFoundInTwoAreasUsesTheLatestDetails() throws Exception {
        saveShops(1, store(MEGA, "Mega Image Domenii"));
        reload();
        jdbcTemplate.update("UPDATE shop_area_cache SET fetched_at = fetched_at - INTERVAL '1' DAY WHERE cell_x = 0");

        choose(ana, milk, MEGA).andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.name").value("Mega Image Domenii"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"osm:node:99", "ChIJplace", "%", "place:", "place:../x?y", "place:ChIJgone"})
    void anUnknownShopIsRefused(String shopId) throws Exception {
        when(placesUsageService.tryUse()).thenReturn(true);

        choose(ana, milk, shopId).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOP_NOT_FOUND"));
    }

    @Test
    void aGooglePlacesShopIsSavedWithItsDetails() throws Exception {
        when(placesUsageService.tryUse()).thenReturn(true);
        when(googlePlacesClient.findPlace("ChIJpenny"))
                .thenReturn(Optional.of(new Place("ChIJpenny", "Penny", 44.457, 26.074)));

        choose(ana, milk, PENNY).andExpect(status().isOk());
        reload();
        choose(ana, milk, PENNY).andExpect(status().isOk());

        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(PENNY))
                .andExpect(jsonPath("$[0].targetShop.name").value("Penny"))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.457));
        verify(placesUsageService, times(1)).tryUse();
    }

    @Test
    void aGooglePlacesShopWithALongIdCanBeChosen() throws Exception {
        String longId = "A".repeat(506);
        when(placesUsageService.tryUse()).thenReturn(true);
        when(googlePlacesClient.findPlace(longId))
                .thenReturn(Optional.of(new Place(longId, "Penny", 44.457, 26.074)));

        choose(ana, milk, ("place:" + longId)).andExpect(status().isOk());
        reload();
        choose(ana, milk, ("place:" + longId)).andExpect(status().isOk());

        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(("place:" + longId)))
                .andExpect(jsonPath("$[0].targetShop.name").value("Penny"))
                .andExpect(jsonPath("$[0].targetShop.latitude").value(44.457));
        verify(placesUsageService, times(1)).tryUse();
    }

    @Test
    void manyProductsMovedToTheSameGooglePlacesShopUseOneRequest() throws Exception {
        when(placesUsageService.tryUse()).thenReturn(true);
        when(googlePlacesClient.findPlace("ChIJpenny"))
                .thenReturn(Optional.of(new Place("ChIJpenny", "Penny", 44.457, 26.074)));
        choose(ana, milk, PENNY).andExpect(status().isOk());

        for (int i = 0; i < 9; i++) {
            long product = shoppingListService.addItem(ana.getId(), "produs" + (char) ('a' + i)).id();
            choose(ana, product, PENNY).andExpect(status().isOk())
                    .andExpect(jsonPath("$.targetShop.name").value("Penny"))
                    .andExpect(jsonPath("$.targetShop.longitude").value(26.074));
        }

        reload();
        getList().andExpect(jsonPath("$[9].targetShop.shopId").value(PENNY));
        verify(placesUsageService, times(1)).tryUse();
        verify(googlePlacesClient, times(1)).findPlace("ChIJpenny");
    }

    @Test
    void aShopInTheListCanBeChosenAgainAfterItsAreaIsDeleted() throws Exception {
        choose(ana, milk, MEGA);
        long bread = shoppingListService.addItem(ana.getId(), "paine").id();
        reload();
        jdbcTemplate.update("DELETE FROM cached_shops");
        jdbcTemplate.update("DELETE FROM shop_area_cache");

        choose(ana, bread, MEGA).andExpect(status().isOk())
                .andExpect(jsonPath("$.targetShop.name").value("Mega Image"));

        User dan = saveUser("dan@example.com");
        long butter = shoppingListService.addItem(dan.getId(), "unt").id();
        choose(dan, butter, MEGA).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHOP_NOT_FOUND"));
    }

    @Test
    void aGooglePlacesShopCannotBeChosenWhenGoogleIsNotAvailable() throws Exception {
        choose(ana, milk, MEGA);
        when(placesUsageService.tryUse()).thenReturn(false, true);
        when(googlePlacesClient.findPlace("ChIJpenny")).thenThrow(new ResourceAccessException("timeout"));

        for (int attempt = 0; attempt < 2; attempt++) {
            choose(ana, milk, PENNY).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("SHOP_DETAILS_UNAVAILABLE"));
        }
        verify(googlePlacesClient, times(1)).findPlace("ChIJpenny");
        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(MEGA));
    }

    @Test
    void anotherUsersProductDoesNotUseGooglePlaces() throws Exception {
        choose(saveUser("dan@example.com"), milk, PENNY).andExpect(status().isNotFound());

        verifyNoInteractions(placesUsageService, googlePlacesClient);
    }

    @Test
    void theShopIdIsRequired() throws Exception {
        for (String body : List.of("{}", "{\"shopId\":\" \"}")) {
            send(HttpMethod.PUT, ana, milk, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        }
    }

    @Test
    void onlyTheOwnerCanChooseAShop() throws Exception {
        choose(ana, milk, MEGA);
        User dan = saveUser("dan@example.com");

        choose(dan, milk, FROO).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        clear(dan, milk).andExpect(status().isNotFound());
        choose(null, milk, FROO).andExpect(status().isUnauthorized());
        clear(null, milk).andExpect(status().isUnauthorized());

        getList().andExpect(jsonPath("$[0].targetShop.shopId").value(MEGA));
    }

    @Test
    void otherChangesKeepTheShop() throws Exception {
        choose(ana, milk, MEGA);

        shoppingListService.updateItem(ana.getId(), milk, "Lapte", true);

        reload();
        getList().andExpect(jsonPath("$[0].name").value("Lapte"))
                .andExpect(jsonPath("$[0].targetShop.shopId").value(MEGA));
    }

    @Test
    void anIncompleteShopIsRefusedByTheDatabase() {
        reload();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE shopping_list_items SET target_shop_id = 'osm:node:1' WHERE id = ?", milk))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shopsFromBothSourcesHaveAnIdInTheSearch() throws Exception {
        when(webSearchService.findShopLocations(any(), any(), any())).thenReturn(List.of(
                new DiscoveredShop("Mega Image", 44.456, 26.073, MEGA),
                new DiscoveredShop("Penny", 44.457, 26.074, "ChIJpenny")));

        mockMvc.perform(request(HttpMethod.POST, "/api/shops/find").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"products\":[\"lapte\"],\"latitude\":44.456,\"longitude\":26.073}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].shopId").value(MEGA))
                .andExpect(jsonPath("$[1].storeName").value("Penny"))
                .andExpect(jsonPath("$[1].shopId").value(PENNY));
    }

    private PhysicalStoreCandidate store(String id, String name) {
        return new PhysicalStoreCandidate(id, name, 44.456, 26.073, "supermarket", "openstreetmap");
    }

    private void saveShops(int cellX, PhysicalStoreCandidate... stores) {
        shopAreaCacheService.save(new MapCell(cellX, 0), "shop=supermarket", 2750, List.of(stores));
    }

    private User saveUser(String email) {
        return userRepository.saveAndFlush(new User(email, "hash", UserRole.USER, Instant.now()));
    }

    private void reload() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions getList() throws Exception {
        return mockMvc.perform(authorized(request(HttpMethod.GET, "/api/me/list"), ana)).andExpect(status().isOk());
    }

    private ResultActions choose(User user, long itemId, String shopId) throws Exception {
        return send(HttpMethod.PUT, user, itemId, "{\"shopId\":\"" + shopId + "\"}");
    }

    private ResultActions clear(User user, long itemId) throws Exception {
        return send(HttpMethod.DELETE, user, itemId, "");
    }

    private ResultActions send(HttpMethod method, User user, long itemId, String body) throws Exception {
        return mockMvc.perform(authorized(request(method, "/api/me/list/" + itemId + "/target-shop"), user)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, User user) {
        return user == null ? request
                : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenService.issueToken(user).token());
    }
}
