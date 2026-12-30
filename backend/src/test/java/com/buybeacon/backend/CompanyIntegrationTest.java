package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.CompanyAuthService;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.WebSearchService;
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
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyIntegrationTest {

    private static final String COMPANIES = "/api/admin/companies";
    private static final String LOGIN = "/api/company/auth/login";
    private static final String ME = "/api/company/me";
    private static final String PASSWORD = "parola-buna";
    private static final String EMAIL = "ana@example.com";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private CompanyAuthService companyAuthService;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private JwtProperties jwtProperties;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private User admin;
    private User user;
    private CompanyDto company;

    @BeforeEach
    void createAccounts() {
        userRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM companies");
        admin = accountService.create("admin@example.com", PASSWORD, UserRole.ADMIN);
        user = accountService.create(EMAIL, PASSWORD, UserRole.USER);
        company = companyAdminService.createCompany(admin.getId(), "Firma Ana", EMAIL, PASSWORD);
    }

    @Test
    void sameEmailCanBelongToAUserAndToACompany() throws Exception {
        String token = companyToken("198.51.100.1");

        send(HttpMethod.GET, ME, token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(company.id()))
                .andExpect(jsonPath("$.name").value("Firma Ana"))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(content().string(not(containsString("$2"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/me/list", COMPANIES, "/api/limits", "/api/products/category?product=paine",
            "/api/products/categories", "/api/auth/options"})
    void companyTokenIsRejectedOutsideCompanyPaths(String path) throws Exception {
        long companyAccountId = jdbcTemplate.queryForObject("SELECT id FROM company_accounts", Long.class);
        jdbcTemplate.update("INSERT INTO users (id, email, password_hash, role, created_at) "
                + "SELECT CAST(? AS BIGINT), 'twin@example.com', 'hash', 'ADMIN', CURRENT_TIMESTAMP "
                + "WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = ?)", companyAccountId, companyAccountId);

        send(HttpMethod.GET, path, companyToken("198.51.100.2"), null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    void appTokensAreRejectedOnCompanyPathsEvenWithTheSameId() throws Exception {
        jdbcTemplate.update("UPDATE company_accounts SET id = ?", user.getId());

        for (User account : new User[]{user, admin}) {
            String token = jwtTokenService.issueToken(account).token();
            send(HttpMethod.GET, ME, token, null).andExpect(status().isUnauthorized());
            send(HttpMethod.GET, "/api/company/stores", token, null).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void appTokenIssuedBeforeCompaniesExistedStillWorks() throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(user.getId().toString())
                .claim("role", "USER").claim("ver", 0).issuedAt(now).expiresAt(now.plusSeconds(60)).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        send(HttpMethod.GET, "/api/me/list", token, null).andExpect(status().isOk());
    }

    @Test
    void companyTokenSubjectCannotBeReadAsAUserId() {
        String subject = jwtDecoder.decode(companyToken("198.51.100.6")).getSubject();

        assertThat(subject).startsWith("company:");
        assertThatThrownBy(() -> Long.valueOf(subject)).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void expiredCompanyTokenIsRejected() throws Exception {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofDays(8)), ZoneOffset.UTC);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("company:" + jdbcTemplate.queryForObject("SELECT id FROM company_accounts", String.class))
                .claim("account_type", "COMPANY").claim("ver", 0)
                .issuedAt(past.instant()).expiresAt(past.instant().plus(jwtProperties.expiration())).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        send(HttpMethod.GET, ME, token, null).andExpect(status().isUnauthorized());
    }

    @Test
    void guestReachesOnlyTheCompanyLogin() throws Exception {
        send(HttpMethod.GET, ME, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, "/api/company/stores", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, "/api/company/anything", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.POST, LOGIN, null, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        for (String email : new String[]{EMAIL, "nimeni@example.com", "fara-arond", "a\\u0000na@example.com", "a\\ud800na@example.com"}) {
            login(email, "alta-parola", "198.51.100.3")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
    }

    @Test
    void tooManyAttemptsBlockOnlyTheCompanyLogin() throws Exception {
        String ip = "198.51.100.4";
        for (int i = 0; i < 10; i++) {
            login(EMAIL, "alta-parola", ip).andExpect(status().isUnauthorized());
        }

        login(EMAIL, PASSWORD, ip).andExpect(status().isTooManyRequests());
        mockMvc.perform(request(HttpMethod.POST, "/api/auth/login").header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON).content(credentials(EMAIL, PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void changingTheAddressDoesNotGiveMoreAttemptsOnACompanyAccount() throws Exception {
        String email = "plafon@example.com";
        companyAdminService.createCompany(admin.getId(), "Plafon", email, PASSWORD);
        for (int i = 0; i < 50; i++) {
            login(email, "alta-parola", "203.0.113." + i).andExpect(status().isUnauthorized());
        }

        login(email, PASSWORD, "203.0.113.200").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        login(EMAIL, PASSWORD, "203.0.113.200").andExpect(status().isOk());
    }

    @Test
    void disabledCompanyLosesItsTokensForGood() throws Exception {
        String oldToken = companyToken("198.51.100.5");

        update("{\"enabled\":false}").andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        send(HttpMethod.GET, ME, oldToken, null).andExpect(status().isUnauthorized());
        login(EMAIL, PASSWORD, "198.51.100.5").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        update("{\"enabled\":true}").andExpect(status().isOk());
        send(HttpMethod.GET, ME, oldToken, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, ME, companyToken("198.51.100.5"), null).andExpect(status().isOk());
    }

    @Test
    void newPasswordFromTheAdminReplacesTheOldOneAndItsTokens() throws Exception {
        String ip = "198.51.100.7";
        String oldToken = companyToken(ip);

        update("{\"password\":\"scurta\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_TOO_SHORT"));
        send(HttpMethod.GET, ME, oldToken, null).andExpect(status().isOk());

        update("{\"password\":\"parola-noua\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Firma Ana"))
                .andExpect(jsonPath("$.enabled").value(true));
        send(HttpMethod.GET, ME, oldToken, null).andExpect(status().isUnauthorized());
        login(EMAIL, PASSWORD, ip).andExpect(status().isUnauthorized());
        login(EMAIL, "parola-noua", ip).andExpect(status().isOk());
        assertThat(accountService.findByCredentials(EMAIL, PASSWORD)).isPresent();
    }

    @Test
    void adminCreatesListsAndRenamesCompanies() throws Exception {
        send(HttpMethod.POST, COMPANIES, adminToken(),
                "{\"name\":\" Lanț SRL \",\"email\":\"LANT@example.com\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Lanț SRL"))
                .andExpect(jsonPath("$.email").value("lant@example.com"))
                .andExpect(jsonPath("$.enabled").value(true));
        update("{\"name\":\"Firma nouă\"}").andExpect(status().isOk());

        send(HttpMethod.GET, COMPANIES, adminToken(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Firma nouă"))
                .andExpect(jsonPath("$[0].enabled").value(true));
    }

    @Test
    void companyEmailIsUnique() throws Exception {
        send(HttpMethod.POST, COMPANIES, adminToken(),
                "{\"name\":\"Alta\",\"email\":\"ANA@example.com\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
        assertThat(companyAdminService.getCompanies()).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"'  ',firma@example.com,parola-buna,INVALID_COMPANY",
            "Fir\\u0000ma,firma@example.com,parola-buna,INVALID_COMPANY",
            "Firma,fir\\u0000ma@example.com,parola-buna,INVALID_EMAIL",
            "Firma,fara-arond,parola-buna,INVALID_EMAIL",
            "Firma,firma@example.com,scurta,PASSWORD_TOO_SHORT"})
    void invalidCompanyIsRejected(String name, String email, String password, String code) throws Exception {
        send(HttpMethod.POST, COMPANIES, adminToken(), "{\"name\":\"" + name + "\",\"email\":\"" + email
                + "\",\"password\":\"" + password + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void theStockLimitOfACompanyCanBeSetAndRemoved() throws Exception {
        update("{\"stockDays\":30}").andExpect(status().isOk())
                .andExpect(jsonPath("$.stockDays").value(30))
                .andExpect(jsonPath("$.enabled").value(true));
        update("{\"name\":\"Firma Ana\"}").andExpect(jsonPath("$.stockDays").value(30));
        for (int days : List.of(-1, 366)) {
            update("{\"stockDays\":" + days + "}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_STOCK_DAYS"));
        }

        update("{\"stockDays\":0}").andExpect(status().isOk()).andExpect(jsonPath("$.stockDays").isEmpty());
    }

    @Test
    void updateNeedsAChangeAndAnExistingCompany() throws Exception {
        update("{}").andExpect(status().isBadRequest());
        send(HttpMethod.PATCH, COMPANIES + "/-1", adminToken(), "{\"enabled\":false}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPANY_NOT_FOUND"));
    }

    @Test
    void onlyAdminsManageCompanies() throws Exception {
        String userToken = jwtTokenService.issueToken(user).token();

        send(HttpMethod.GET, COMPANIES, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, COMPANIES, userToken, null).andExpect(status().isForbidden());
        send(HttpMethod.PATCH, COMPANIES + "/" + company.id(), userToken, "{\"enabled\":false}")
                .andExpect(status().isForbidden());
    }

    private String companyToken(String ip) {
        return companyAuthService.login(EMAIL, PASSWORD, ip).token();
    }

    private String adminToken() {
        return jwtTokenService.issueToken(admin).token();
    }

    private ResultActions update(String body) throws Exception {
        return send(HttpMethod.PATCH, COMPANIES + "/" + company.id(), adminToken(), body);
    }

    private ResultActions login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, LOGIN).header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON).content(credentials(email, password)));
    }

    private String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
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
