package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.LoginAttemptLimiter;
import com.buybeacon.backend.service.PasswordCheck;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangePasswordIntegrationTest {

    private static final String PASSWORD = "parola-buna";
    private static final String NEW_PASSWORD = "parola-noua";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private LoginAttemptLimiter loginAttemptLimiter;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void everyAccountCanChangeItsPassword(UserRole role) throws Exception {
        String email = "change-" + role.name().toLowerCase() + "@example.com";
        accountService.create(email, PASSWORD, role);
        String usedDevice = login(email, PASSWORD);
        String otherDevice = login(email, PASSWORD);

        String newToken = token(changePassword(usedDevice, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty()));

        assertAccountPath(newToken, 404);
        assertAccountPath(usedDevice, 401);
        assertAccountPath(otherDevice, 401);
        sendLogin(email, PASSWORD).andExpect(status().isUnauthorized());
        sendLogin(email, NEW_PASSWORD).andExpect(status().isOk());
        assertThat(userRepository.findByEmail(email).orElseThrow().getRole()).isEqualTo(role);
    }

    @Test
    void wrongCurrentPasswordChangesNothing() throws Exception {
        String email = "wrong@example.com";
        accountService.create(email, PASSWORD, UserRole.USER);
        String token = login(email, PASSWORD);

        for (String current : new String[]{"parola-gresita", ""}) {
            changePassword(token, current, NEW_PASSWORD)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"))
                    .andExpect(jsonPath("$.status").value("400"));
        }

        assertAccountPath(token, 404);
        sendLogin(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void newPasswordFollowsTheRegistrationRules() throws Exception {
        accountService.create("rules@example.com", PASSWORD, UserRole.USER);
        String token = login("rules@example.com", PASSWORD);

        assertRejected(token, "1234567", "PASSWORD_TOO_SHORT");
        assertRejected(token, "x".repeat(73), "PASSWORD_TOO_LONG");
        assertRejected(token, PASSWORD, "PASSWORD_UNCHANGED");
        mockMvc.perform(put("/api/me/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyOneAccountIsChanged() throws Exception {
        accountService.create("first@example.com", PASSWORD, UserRole.USER);
        accountService.create("second@example.com", PASSWORD, UserRole.USER);
        String second = login("second@example.com", PASSWORD);

        changePassword(login("first@example.com", PASSWORD), PASSWORD, NEW_PASSWORD).andExpect(status().isOk());

        assertAccountPath(second, 404);
        sendLogin("second@example.com", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void guessingTheCurrentPasswordIsLimited() throws Exception {
        accountService.create("limited@example.com", PASSWORD, UserRole.USER);
        String token = login("limited@example.com", PASSWORD);
        for (int i = 0; i < 10; i++) {
            changePassword(token, "parola-gresita", NEW_PASSWORD).andExpect(status().isBadRequest());
        }

        changePassword(token, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void lockedLoginDoesNotStopAPasswordChangeWhichUnlocksIt() throws Exception {
        String email = "locked@example.com";
        accountService.create(email, PASSWORD, UserRole.USER);
        String token = login(email, PASSWORD);
        lockLogin(email);
        sendLogin(email, PASSWORD).andExpect(status().isTooManyRequests());

        changePassword(token, PASSWORD, NEW_PASSWORD).andExpect(status().isOk());

        sendLogin(email, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void onlyOneOfSeveralSimultaneousChangesSucceeds() throws Exception {
        User user = accountService.create("parallel@example.com", PASSWORD, UserRole.USER);
        String token = login("parallel@example.com", PASSWORD);
        try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
            List<Callable<Integer>> changes = IntStream.range(0, 5)
                    .<Callable<Integer>>mapToObj(i -> () -> changePassword(token, PASSWORD, "parola-noua-" + i)
                            .andReturn().getResponse().getStatus())
                    .toList();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : executor.invokeAll(changes)) {
                statuses.add(result.get());
            }

            assertThat(statuses).containsOnlyOnce(200).allMatch(code -> code == 200 || code == 400 || code == 401);
        } finally {
            userRepository.deleteById(user.getId());
        }
    }

    @Test
    void aGuestCannotChangeAPassword() throws Exception {
        mockMvc.perform(put("/api/me/password").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    void aTokenWithoutAVersionIsRejected() throws Exception {
        User user = accountService.create("old@example.com", PASSWORD, UserRole.USER);
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(jwtProperties.expiration()))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        assertAccountPath(token, 401);
    }

    private void lockLogin(String email) {
        int client = 0;
        while (loginAttemptLimiter.tryAcquire(PasswordCheck.LOGIN, email, "lock-" + client)) {
            client++;
        }
    }

    private void assertRejected(String token, String newPassword, String code) throws Exception {
        changePassword(token, PASSWORD, newPassword)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    private void assertAccountPath(String token, int expectedStatus) throws Exception {
        mockMvc.perform(get("/api/me/anything").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().is(expectedStatus));
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mockMvc.perform(put("/api/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", current, "newPassword", next))));
    }

    private String login(String email, String password) throws Exception {
        return token(sendLogin(email, password).andExpect(status().isOk()));
    }

    private ResultActions sendLogin(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", password))));
    }

    private String token(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).path("token").asString();
    }

    private String json(Map<String, String> body) {
        return objectMapper.writeValueAsString(body);
    }
}
