package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.AppSetting;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.AppSettingRepository;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.WebSearchService;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ShoppingListIntegrationTest {

    private static final String LIST = "/api/me/list";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ShoppingListItemRepository itemRepository;
    @Autowired
    private AppSettingRepository appSettingRepository;
    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void aNewListIsEmptyAndKeepsTheOrderOfAddedProducts() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        getList(ana).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));

        add(ana, "Pâine").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Pâine"))
                .andExpect(jsonPath("$.resolved").value(false))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        add(ana, "  lapte \t de   capră ").andExpect(status().isCreated());
        add(ana, "Apă").andExpect(status().isCreated());

        getList(ana).andExpect(jsonPath("$[*].name", contains("Pâine", "lapte de capră", "Apă")));
    }

    @Test
    void theSameProductIsNotAddedTwice() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        add(ana, "Pâine").andExpect(status().isCreated());

        for (String name : new String[]{"Pâine", "paine", " PAINE "}) {
            add(ana, name).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PRODUCT_ALREADY_IN_LIST"));
        }
        add(tokenFor("dan@example.com", UserRole.USER), "Pâine").andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u0000", "\u0301"})
    void aNameIsRequired(String name) throws Exception {
        add(tokenFor("ana@example.com", UserRole.USER), name)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PRODUCT_NAME_REQUIRED"));
    }

    @Test
    void theNameLengthIsLimited() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);

        add(ana, "a".repeat(255)).andExpect(status().isCreated());
        add(ana, "b".repeat(256)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PRODUCT_NAME_TOO_LONG"));
        add(ana, "\uAC01".repeat(255)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PRODUCT_NAME_TOO_LONG"));
    }

    @Test
    void nameAndStateCanBeChangedSeparately() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        long id = idOf(add(ana, "Pâine"));

        update(ana, id, Map.of("resolved", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pâine"))
                .andExpect(jsonPath("$.resolved").value(true));
        update(ana, id, Map.of("name", "PAINE")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("PAINE"))
                .andExpect(jsonPath("$.resolved").value(true));
        update(ana, id, Map.of()).andExpect(status().isBadRequest());
        update(ana, id, Map.of("name", " ")).andExpect(status().isBadRequest());
    }

    @Test
    void aProductCannotTakeTheNameOfAnother() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        add(ana, "Pâine");
        long milk = idOf(add(ana, "Lapte"));

        update(ana, milk, Map.of("name", "paine")).andExpect(status().isConflict());

        getList(ana).andExpect(jsonPath("$[*].name", contains("Pâine", "Lapte")));
    }

    @Test
    void aDeletedProductCanBeAddedAgain() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        long id = idOf(add(ana, "Pâine"));

        send(HttpMethod.DELETE, LIST + "/" + id, ana, null).andExpect(status().isNoContent());
        send(HttpMethod.DELETE, LIST + "/" + id, ana, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

        add(ana, "Pâine").andExpect(status().isCreated());
    }

    @Test
    void nobodyReachesTheListOfAnotherAccount() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        long id = idOf(add(ana, "Pâine"));

        for (String other : List.of(
                tokenFor("dan@example.com", UserRole.USER), tokenFor("admin@example.com", UserRole.ADMIN))) {
            getList(other).andExpect(jsonPath("$", empty()));
            update(other, id, Map.of("resolved", true)).andExpect(status().isNotFound());
            send(HttpMethod.DELETE, LIST + "/" + id, other, null).andExpect(status().isNotFound());
        }

        getList(ana).andExpect(jsonPath("$[0].name").value("Pâine")).andExpect(jsonPath("$[0].resolved").value(false));
    }

    @Test
    void aGuestHasNoServerList() throws Exception {
        send(HttpMethod.GET, LIST, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.POST, LIST, null, Map.of("name", "Pâine")).andExpect(status().isUnauthorized());
    }

    @Test
    void anInvalidIdIsABadRequest() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);

        send(HttpMethod.DELETE, LIST + "/abc", ana, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void theListStopsAtTheLimit() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        for (int i = 0; i < 50; i++) {
            add(ana, "produs " + i).andExpect(status().isCreated());
        }

        add(ana, "produs 50").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRODUCT_LIMIT_EXCEEDED"));
        add(ana, "produs 1").andExpect(status().isConflict());
    }

    @Test
    void aLowerLimitKeepsTheExistingProducts() throws Exception {
        String ana = tokenFor("ana@example.com", UserRole.USER);
        long id = idOf(add(ana, "Pâine"));
        add(ana, "Lapte");
        appSettingRepository.saveAndFlush(new AppSetting("user.max-products", "1"));

        getList(ana).andExpect(jsonPath("$.length()").value(2));
        update(ana, id, Map.of("resolved", true)).andExpect(status().isOk());
        add(ana, "Apă").andExpect(status().isForbidden());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousAddsRespectTheLimit() throws Exception {
        User user = saveUser("parallel@example.com", UserRole.USER);
        String token = jwtTokenService.issueToken(user).token();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 48; i++) {
                add(token, "produs " + i).andExpect(status().isCreated());
            }

            assertThat(statuses(executor, i -> add(token, "nou " + i))).containsExactlyInAnyOrder(201, 201, 403, 403, 403, 403, 403, 403);
            assertThat(itemRepository.countByUserId(user.getId())).isEqualTo(50);
        } finally {
            userRepository.deleteById(user.getId());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousDeletesOfTheSameProductSucceedOnce() throws Exception {
        User user = saveUser("parallel-delete@example.com", UserRole.USER);
        String token = jwtTokenService.issueToken(user).token();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            String path = LIST + "/" + idOf(add(token, "Pâine"));

            assertThat(statuses(executor, i -> send(HttpMethod.DELETE, path, token, null)))
                    .containsExactlyInAnyOrder(204, 404, 404, 404, 404, 404, 404, 404);
        } finally {
            userRepository.deleteById(user.getId());
        }
    }

    private List<Integer> statuses(ExecutorService executor, RequestByIndex request) throws Exception {
        List<Callable<Integer>> calls = IntStream.range(0, 8)
                .<Callable<Integer>>mapToObj(i -> () -> request.send(i).andReturn().getResponse().getStatus())
                .toList();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : executor.invokeAll(calls)) {
            statuses.add(result.get());
        }
        return statuses;
    }

    private interface RequestByIndex {
        ResultActions send(int index) throws Exception;
    }

    private User saveUser(String email, UserRole role) {
        return userRepository.saveAndFlush(new User(email, "hash", role, Instant.now()));
    }

    private String tokenFor(String email, UserRole role) {
        return jwtTokenService.issueToken(saveUser(email, role)).token();
    }

    private long idOf(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).path("id").asLong();
    }

    private ResultActions getList(String token) throws Exception {
        return send(HttpMethod.GET, LIST, token, null);
    }

    private ResultActions add(String token, String name) throws Exception {
        return send(HttpMethod.POST, LIST, token, Map.of("name", name));
    }

    private ResultActions update(String token, long id, Map<String, Object> body) throws Exception {
        return send(HttpMethod.PUT, LIST + "/" + id, token, body);
    }

    private ResultActions send(HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(builder);
    }
}
