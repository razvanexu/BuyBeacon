package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserAdminIntegrationTest {

    private static final String USERS_PATH = "/api/admin/users";
    private static final String PASSWORD = "parola-buna";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private User admin;
    private User user;

    @BeforeEach
    void createAccounts() {
        userRepository.deleteAll();
        admin = accountService.create("admin@example.com", PASSWORD, UserRole.ADMIN);
        user = accountService.create("ana@example.com", PASSWORD, UserRole.USER);
    }

    @Test
    void adminListsTheAccountsWithoutPasswords() throws Exception {
        mockMvc.perform(get(USERS_PATH).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].role").value("ADMIN"))
                .andExpect(jsonPath("$[1].id").value(user.getId()))
                .andExpect(jsonPath("$[1].email").value("ana@example.com"))
                .andExpect(jsonPath("$[1].role").value("USER"))
                .andExpect(jsonPath("$[1].enabled").value(true))
                .andExpect(jsonPath("$[1].createdAt").isNotEmpty())
                .andExpect(content().string(not(containsString("$2"))));
    }

    @Test
    void onlyAdminsReachTheEndpoints() throws Exception {
        mockMvc.perform(get(USERS_PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(USERS_PATH).header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden());
        update(bearer(user), user.getId(), "{\"role\":\"ADMIN\"}").andExpect(status().isForbidden());

        assertThat(reload(user).getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void disabledAccountLosesItsTokensForGood() throws Exception {
        String oldToken = bearer(user);

        update(bearer(admin), user.getId(), "{\"enabled\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.role").value("USER"));
        assertAccountPath(oldToken, 401);
        login("ana@example.com").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        update(bearer(admin), user.getId(), "{\"enabled\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
        assertAccountPath(oldToken, 401);
        login("ana@example.com").andExpect(status().isOk());
        assertAccountPath(bearer(reload(user)), 404);
    }

    @Test
    void enablingAnActiveAccountKeepsItsTokens() throws Exception {
        String token = bearer(user);

        update(bearer(admin), user.getId(), "{\"enabled\":true}").andExpect(status().isOk());

        assertAccountPath(token, 404);
    }

    @Test
    void roleChangeAppliesToTheTokensInUse() throws Exception {
        String token = bearer(user);

        update(bearer(admin), user.getId(), "{\"role\":\"ADMIN\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(get(USERS_PATH).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());

        update(bearer(admin), user.getId(), "{\"role\":\"USER\"}").andExpect(status().isOk());
        mockMvc.perform(get(USERS_PATH).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"enabled\":false}", "{\"role\":\"USER\"}"})
    void adminCannotChangeTheirOwnAccount(String body) throws Exception {
        update(bearer(admin), admin.getId(), body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANNOT_CHANGE_OWN_ACCOUNT"));

        assertThat(reload(admin).isEnabled()).isTrue();
        assertThat(reload(admin).getRole()).isEqualTo(UserRole.ADMIN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"role\":\"OWNER\"}", "{\"enabled\":\"maybe\"}", "{not json", ""})
    void invalidChangeIsRejected(String body) throws Exception {
        update(bearer(admin), user.getId(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknownAccountIsReported() throws Exception {
        update(bearer(admin), Long.MAX_VALUE, "{\"enabled\":false}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void twoAdminsCannotDisableEachOther() throws Exception {
        User secondAdmin = accountService.create("second@example.com", PASSWORD, UserRole.ADMIN);
        String firstToken = bearer(admin);
        String secondToken = bearer(secondAdmin);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Callable<Integer>> changes = List.of(
                    () -> update(firstToken, secondAdmin.getId(), "{\"enabled\":false}")
                            .andReturn().getResponse().getStatus(),
                    () -> update(secondToken, admin.getId(), "{\"enabled\":false}")
                            .andReturn().getResponse().getStatus());
            int succeeded = 0;
            for (var result : executor.invokeAll(changes)) {
                if (result.get() == 200) {
                    succeeded++;
                }
            }

            assertThat(succeeded).isEqualTo(1);
            assertThat(userRepository.findAllByOrderById())
                    .filteredOn(found -> found.getRole() == UserRole.ADMIN && found.isEnabled())
                    .hasSize(1);
        } finally {
            userRepository.deleteAll();
        }
    }

    private ResultActions update(String authorization, long id, String body) throws Exception {
        return mockMvc.perform(put(USERS_PATH + "/" + id)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions login(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"));
    }

    private void assertAccountPath(String authorization, int expectedStatus) throws Exception {
        mockMvc.perform(get("/api/me/anything").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().is(expectedStatus));
    }

    private User reload(User account) {
        return userRepository.findById(account.getId()).orElseThrow();
    }

    private String bearer(User account) {
        return "Bearer " + jwtTokenService.issueToken(account).token();
    }
}
