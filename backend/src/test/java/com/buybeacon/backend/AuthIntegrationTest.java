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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    private static final String EMAIL = "ana@example.com";
    private static final String PASSWORD = "parola-buna";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    @Test
    void registerCreatesAUserWithAHashedPassword() throws Exception {
        String token = token(register(EMAIL, PASSWORD).andExpect(status().isCreated()));

        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(user.getRole()).isEqualTo(UserRole.USER);
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);

        Jwt jwt = jwtDecoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString(JwtTokenService.ROLE_CLAIM)).isEqualTo("USER");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void loginIgnoresEmailCaseAndOuterSpaces() throws Exception {
        register(" Ana@Example.com ", PASSWORD).andExpect(status().isCreated());

        login("ANA@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        register(EMAIL, PASSWORD).andExpect(status().isCreated());

        register("ANA@example.com", "alta-parola").andExpect(status().isConflict());
    }

    @Test
    void failedLoginDoesNotRevealWhichFieldWasWrong() throws Exception {
        register(EMAIL, PASSWORD);

        String wrongPassword = login(EMAIL, "parola-gresita")
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        login("nimeni@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(wrongPassword));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fara-arond", "a\0na@example.com"})
    void loginWithAMalformedEmailLooksLikeAnyFailedLogin(String email) throws Exception {
        login(email, PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void disabledAccountCannotLogIn() throws Exception {
        register(EMAIL, PASSWORD);
        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        user.setEnabled(false);
        userRepository.saveAndFlush(user);

        login(EMAIL, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"))
                .andExpect(jsonPath("$.token").doesNotExist());
        login(EMAIL, "parola-gresita")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void tooManyFailedLoginsAreBlockedPerAddress() throws Exception {
        String email = "blocked@example.com";
        register(email, PASSWORD);
        for (int i = 0; i < 10; i++) {
            loginFrom("203.0.113.1", email, "parola-gresita").andExpect(status().isUnauthorized());
        }

        loginFrom("203.0.113.1", email, PASSWORD).andExpect(status().isTooManyRequests());
        loginFrom("203.0.113.2", email, PASSWORD).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ana", "ana@example", "ana@@example.com", "ana maria@example.com"})
    void invalidEmailIsRejected(String email) throws Exception {
        register(email, PASSWORD).andExpect(status().isBadRequest());
    }

    @Test
    void passwordLengthIsLimited() throws Exception {
        register("a@example.com", "1234567").andExpect(status().isBadRequest());
        register("b@example.com", "12345678").andExpect(status().isCreated());
        register("c@example.com", "x".repeat(72)).andExpect(status().isCreated());
        register("d@example.com", "x".repeat(73)).andExpect(status().isBadRequest());
        register("e@example.com", "ă".repeat(37)).andExpect(status().isBadRequest());
    }

    @Test
    void loginWithATooLongPasswordIsJustWrong() throws Exception {
        register(EMAIL, "x".repeat(72)).andExpect(status().isCreated());

        login(EMAIL, "x".repeat(73)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/register", "/api/auth/login"})
    void missingFieldsAndMalformedJsonReturn400(String path) throws Exception {
        for (String body : new String[]{"{}", "{not json", ""}) {
            mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void expiredTokenIsRejected() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofDays(8)), ZoneOffset.UTC);
        User user = userRepository.saveAndFlush(new User(EMAIL, "hash", UserRole.USER, Instant.now()));
        String token = new JwtTokenService(jwtEncoder, jwtProperties, past).issueToken(user).token();

        assertThatThrownBy(() -> jwtDecoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String[] parts = token(register(EMAIL, PASSWORD)).split("\\.");
        String otherSignature = new StringBuilder(parts[2]).reverse().toString();

        assertThatThrownBy(() -> jwtDecoder.decode(parts[0] + "." + parts[1] + "." + otherSignature))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void existingEndpointsStayPublic() throws Exception {
        mockMvc.perform(get("/api/products/categories")).andExpect(status().isOk());
        mockMvc.perform(post("/api/shops/find").contentType(MediaType.APPLICATION_JSON)
                .content("{\"products\":[\"paine\"],\"latitude\":44.46,\"longitude\":26.07}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/no-such-page")).andExpect(status().isNotFound());
    }

    private ResultActions register(String email, String password) throws Exception {
        return send("/api/auth/register", email, password);
    }

    private ResultActions login(String email, String password) throws Exception {
        return send("/api/auth/login", email, password);
    }

    private ResultActions loginFrom(String ip, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private ResultActions send(String path, String email, String password) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private String token(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).path("token").asString();
    }
}
