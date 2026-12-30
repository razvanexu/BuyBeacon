package com.buybeacon.backend;

import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.service.ProductCategoryService;
import com.buybeacon.backend.service.TaxonomyService;
import org.junit.jupiter.api.BeforeEach;
import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.AppSettingRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProductLimitIntegrationTest {

    private static final String GUEST = null;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppSettingRepository appSettingRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;
    @MockitoBean
    private ProductCategoryService productCategoryService;
    @MockitoBean
    private TaxonomyService taxonomyService;

    @BeforeEach
    void everyProductHasItsOwnShopTypes() {
        when(productCategoryService.findTaxonomyIds(any())).thenAnswer(invocation -> invocation
                .<Collection<String>>getArgument(0).stream().collect(Collectors.toMap(name -> name, name -> name)));
        when(taxonomyService.resolveShopTypes(anyString()))
                .thenAnswer(invocation -> types(invocation.getArgument(0)));
    }

    @Test
    void guestCanSearchForThreeProducts() throws Exception {
        search(GUEST, products(3)).andExpect(status().isOk());

        verify(webSearchService, times(3)).findShopLocations(any(), any(), any());
    }

    @Test
    void guestSearchOverTheLimitIsRejectedBeforeAnyExternalCall() throws Exception {
        search(GUEST, products(4))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRODUCT_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.error").value("At most 3 products are allowed."))
                .andExpect(jsonPath("$.status").value("403"));

        verifyNoInteractions(webSearchService, googlePlacesClient);
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void everyAccountCanSearchForFiftyProducts(UserRole role) throws Exception {
        String token = tokenFor(role);

        search(token, products(50)).andExpect(status().isOk());
        verify(productCategoryService, times(1)).findTaxonomyIds(any());
        search(token, products(51)).andExpect(status().isForbidden());
    }

    @Test
    void theStockRequestHasTheSameLimitsAndNeverSearchesTheMap() throws Exception {
        stock(GUEST, products(3)).andExpect(status().isOk());
        stock(GUEST, products(4)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRODUCT_LIMIT_EXCEEDED"));
        stock(tokenFor(UserRole.USER), products(50)).andExpect(status().isOk());
        stock(GUEST, List.of(" ")).andExpect(status().isBadRequest());

        verifyNoInteractions(webSearchService, googlePlacesClient);
    }

    @Test
    void repeatedAndBlankProductsAreNeitherCountedNorSearched() throws Exception {
        search(GUEST, Arrays.asList("paine", "paine", "", " ", null, "lapte", "paine", "oua")).andExpect(status().isOk());

        verify(webSearchService, times(3)).findShopLocations(any(), any(), any());
    }

    @Test
    void aListWithOnlyBlankProductsIsRejected() throws Exception {
        search(GUEST, Arrays.asList("", " ", null)).andExpect(status().isBadRequest());
    }

    @Test
    void changedLimitsApplyWithoutARestart() throws Exception {
        String token = tokenFor(UserRole.USER);
        set("guest.max-products", "5");
        set("user.max-products", "6");

        search(GUEST, products(5)).andExpect(status().isOk());
        search(GUEST, products(6)).andExpect(status().isForbidden());
        search(token, products(6)).andExpect(status().isOk());
        search(token, products(7)).andExpect(status().isForbidden());
    }

    @Test
    void theLimitOfTheCallerIsReadable() throws Exception {
        limit(GUEST).andExpect(status().isOk()).andExpect(jsonPath("$.maxProducts").value(3));
        limit(tokenFor(UserRole.USER)).andExpect(status().isOk()).andExpect(jsonPath("$.maxProducts").value(50));

        set("guest.max-products", "4");
        limit(GUEST).andExpect(jsonPath("$.maxProducts").value(4));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "0", "-1", "99999999999"})
    void anInvalidSettingFallsBackToTheDefault(String value) throws Exception {
        set("guest.max-products", value);

        limit(GUEST).andExpect(jsonPath("$.maxProducts").value(3));
    }

    @Test
    void aMissingSettingFallsBackToTheDefault() throws Exception {
        appSettingRepository.deleteAll();
        appSettingRepository.flush();

        limit(GUEST).andExpect(jsonPath("$.maxProducts").value(3));
        limit(tokenFor(UserRole.USER)).andExpect(jsonPath("$.maxProducts").value(50));
    }

    private List<String> products(int count) {
        return IntStream.range(0, count).mapToObj(i -> "produs " + i).toList();
    }

    private void set(String key, String value) {
        appSettingRepository.saveAndFlush(new AppSetting(key, value));
    }

    private String tokenFor(UserRole role) {
        User user = userRepository.saveAndFlush(new User("ana@example.com", "hash", role, Instant.now()));
        return jwtTokenService.issueToken(user).token();
    }

    private ResultActions limit(String token) throws Exception {
        return mockMvc.perform(withToken(get("/api/limits"), token));
    }

    private ResultActions search(String token, List<String> products) throws Exception {
        return send("/api/shops/find", token, products);
    }

    private ResultActions stock(String token, List<String> products) throws Exception {
        return send("/api/shops/stock", token, products);
    }

    private ResultActions send(String path, String token, List<String> products) throws Exception {
        return mockMvc.perform(withToken(post(path), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Collections.singletonMap("products", products))));
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return token == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static ShopTypes types(String name) {
        return new ShopTypes(true, List.of("shop=" + name), List.of(), List.of());
    }
}
