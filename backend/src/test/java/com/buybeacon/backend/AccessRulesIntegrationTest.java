package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccessRulesIntegrationTest {

    private static final String PUBLIC_PATH = "/api/products/categories";
    private static final String ACCOUNT_PATH = "/api/me/anything";
    private static final String ADMIN_PATH = "/api/admin/anything";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void guestReachesOnlyPublicPaths() throws Exception {
        mockMvc.perform(get(PUBLIC_PATH)).andExpect(status().isOk());
        mockMvc.perform(get("/api/products/category").param("product", "paine")).andExpect(status().isOk());
        mockMvc.perform(post("/api/shops/find").contentType(MediaType.APPLICATION_JSON)
                .content("{\"products\":[\"paine\"]}")).andExpect(status().isOk());

        for (String path : new String[]{ACCOUNT_PATH, ADMIN_PATH}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                    .andExpect(jsonPath("$.status").value("401"))
                    .andExpect(jsonPath("$.error").isNotEmpty());
        }
    }

    @Test
    void userReachesAccountPathsButNotAdminPaths() throws Exception {
        String token = tokenFor(saveUser(UserRole.USER));

        getWithToken(PUBLIC_PATH, token).andExpect(status().isOk());
        getWithToken(ACCOUNT_PATH, token).andExpect(status().isNotFound());
        getWithToken(ADMIN_PATH, token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("403"))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void adminReachesAdminPaths() throws Exception {
        String token = tokenFor(saveUser(UserRole.ADMIN));

        getWithToken(ACCOUNT_PATH, token).andExpect(status().isNotFound());
        getWithToken(ADMIN_PATH, token).andExpect(status().isNotFound());
    }

    @Test
    void theRoleComesFromTheDatabaseNotFromTheToken() throws Exception {
        User user = saveUser(UserRole.ADMIN);
        String token = tokenFor(user);
        user.setRole(UserRole.USER);
        userRepository.saveAndFlush(user);

        getWithToken(ADMIN_PATH, token).andExpect(status().isForbidden());
    }

    @Test
    void disabledOrDeletedAccountIsRejectedEvenWithAValidToken() throws Exception {
        User user = saveUser(UserRole.USER);
        String token = tokenFor(user);

        user.setEnabled(false);
        userRepository.saveAndFlush(user);
        getWithToken(ACCOUNT_PATH, token).andExpect(status().isUnauthorized());

        userRepository.delete(user);
        userRepository.flush();
        getWithToken(ACCOUNT_PATH, token).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {PUBLIC_PATH, ACCOUNT_PATH})
    void expiredOrInvalidTokenIsRejectedEverywhere(String path) throws Exception {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofDays(8)), ZoneOffset.UTC);
        String expired = new JwtTokenService(jwtEncoder, jwtProperties, past)
                .issueToken(saveUser(UserRole.USER)).token();

        getWithToken(path, expired).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value("401"));
        getWithToken(path, "not-a-token").andExpect(status().isUnauthorized());
    }

    private User saveUser(UserRole role) {
        return userRepository.saveAndFlush(new User("ana@example.com", "hash", role, Instant.now()));
    }

    private String tokenFor(User user) {
        return jwtTokenService.issueToken(user).token();
    }

    private ResultActions getWithToken(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
