package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.EmailSender;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.WebSearchService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CompanyManagerIntegrationTest {

    private static final String COMPANIES = "/api/admin/companies";
    private static final String MANAGERS = "/api/company/managers";
    private static final String STORES = "/api/company/stores";
    private static final String LOGIN = "/api/company/auth/login";
    private static final String SET_PASSWORD = "/api/company/auth/password";
    private static final String REQUEST_LINK = "/api/company/auth/password-link";
    private static final String PASSWORD = "parola-buna";
    private static final Pattern LINK = Pattern.compile("https://portal\\.example\\.com/firma/parola#([A-Za-z0-9_-]{43})");
    private static final Set<String> ROUTES_FOR_MANAGERS = Set.of(
            "GET /api/company/me",
            "GET /api/company/stores",
            "GET /api/company/stores/{storeId}/products",
            "GET /api/company/stores/{storeId}/products/file",
            "PUT /api/company/stores/{storeId}/products",
            "POST /api/company/stores/{storeId}/products/copy");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @MockitoBean
    private EmailSender sender;
    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private final String testId = UUID.randomUUID().toString().substring(0, 8);
    private final List<Long> companyIds = new ArrayList<>();
    private User admin;
    private String adminToken;
    private long companyId;
    private String owner;

    @BeforeEach
    void createCompany() throws Exception {
        when(sender.isConfigured()).thenReturn(true);
        setEmails(true);
        admin = accountService.create(email("admin"), PASSWORD, UserRole.ADMIN);
        adminToken = jwtTokenService.issueToken(admin).token();
        companyId = addCompany("Prima", "prima");
        owner = logIn(email("prima"), PASSWORD);
    }

    @AfterEach
    void deleteOnlyWhatThisTestCreated() {
        setEmails(false);
        companyRepository.deleteAllById(companyIds);
        userRepository.deleteById(admin.getId());
    }

    @Test
    void aManagerChoosesAPasswordWithTheEmailedLink() throws Exception {
        send(HttpMethod.POST, MANAGERS, owner, manager("Ana Pop", "ana", "0722 000 000"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ana Pop"))
                .andExpect(jsonPath("$.phone").value("0722 000 000"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.passwordSet").value(false))
                .andExpect(content().string(not(containsString("parola"))));
        String token = sentToken("ana", "Ești responsabil de magazin pe BuyBeacon");
        assertThat(jdbcTemplate.queryForList("SELECT token_hash FROM company_password_links", String.class))
                .doesNotContain(token);
        assertThat(lifetime("ana")).isCloseTo(Duration.ofDays(3), Duration.ofMinutes(5));
        for (String password : List.of(PASSWORD, "unknown-user", "null")) {
            tryLogIn("ana", password).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        setPassword(token, "scurta").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_TOO_SHORT"));
        String session = read(setPassword(token, PASSWORD).andExpect(status().isOk()), "$.token");
        send(HttpMethod.GET, "/api/company/me", session, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Prima"))
                .andExpect(jsonPath("$.email").value(email("ana")))
                .andExpect(jsonPath("$.role").value("MANAGER"));
        tryLogIn("ana", PASSWORD).andExpect(status().isOk());
        send(HttpMethod.GET, MANAGERS, owner, null).andExpect(jsonPath("$[0].passwordSet").value(true));

        setPassword(token, "alta-parola").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LINK"));
        verify(sender, after(300).never()).send(eq(email("ana")), eq("Parola contului BuyBeacon a fost schimbată"),
                anyString(), anyString());
    }

    @Test
    void aCompanyWithoutAPasswordGetsTheLinkToo() throws Exception {
        String company = send(HttpMethod.POST, COMPANIES, adminToken,
                "{\"name\":\"A & B <SRL>\",\"email\":\"" + email("noua") + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.passwordSet").value(false))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        companyIds.add(((Number) JsonPath.read(company, "$.id")).longValue());

        String session = read(setPassword(sentToken("noua", "Contul firmei tale pe BuyBeacon"), PASSWORD), "$.token");
        send(HttpMethod.GET, "/api/company/me", session, null).andExpect(jsonPath("$.role").value("ADMIN"));
        send(HttpMethod.GET, MANAGERS, session, null).andExpect(status().isOk());

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(sender).send(eq(email("noua")), anyString(), anyString(), html.capture());
        assertThat(html.getValue()).contains("A &amp; B &lt;SRL&gt;").doesNotContain("<SRL>");
    }

    @Test
    void anExpiredOrUnknownLinkIsRefused() throws Exception {
        addManager("Ana", "ana");
        String token = sentToken("ana");
        jdbcTemplate.update("UPDATE company_password_links SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1' MINUTE");

        for (String wrong : List.of(token, "", "a".repeat(43))) {
            setPassword(wrong, PASSWORD).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_LINK"));
        }
        send(HttpMethod.POST, SET_PASSWORD, null, "{\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LINK"));
    }

    @Test
    void aForgottenPasswordIsReplacedThroughAnHourLongLink() throws Exception {
        requestLink("prima", "198.51.100.10").andExpect(status().isAccepted()).andExpect(content().string(""));
        requestLink("nimeni", "198.51.100.10").andExpect(status().isAccepted()).andExpect(content().string(""));

        String token = sentToken("prima", "Pune o parolă nouă pe BuyBeacon");
        verify(sender, never()).send(eq(email("nimeni")), anyString(), anyString(), anyString());
        assertThat(lifetime("prima")).isCloseTo(Duration.ofHours(1), Duration.ofMinutes(5));
        send(HttpMethod.GET, "/api/company/me", owner, null).andExpect(status().isOk());

        setPassword(token, "parola-noua").andExpect(status().isOk());
        send(HttpMethod.GET, "/api/company/me", owner, null).andExpect(status().isUnauthorized());
        tryLogIn("prima", PASSWORD).andExpect(status().isUnauthorized());
        tryLogIn("prima", "parola-noua").andExpect(status().isOk());
        verify(sender, timeout(5000)).send(eq(email("prima")), eq("Parola contului BuyBeacon a fost schimbată"),
                anyString(), anyString());
    }

    @Test
    void codesAskedForInTheAppDoNotBlockTheLinkOfACompany() throws Exception {
        mockMvc.perform(request(HttpMethod.POST, "/api/auth/password-reset").header("CF-Connecting-IP", "198.51.100.15")
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email("prima") + "\"}"))
                .andExpect(status().isAccepted());

        requestLink("prima", "198.51.100.16").andExpect(status().isAccepted());

        setPassword(sentToken("prima", "Pune o parolă nouă pe BuyBeacon"), "parola-noua").andExpect(status().isOk());
    }

    @Test
    void oneMoreLinkCanBeSentEachMinuteAndAnyOfThemWorksOnce() throws Exception {
        long manager = addManager("Ana", "ana");
        String first = sentToken("ana");
        send(HttpMethod.POST, MANAGERS + "/" + manager + "/password-link", owner, null).andExpect(status().isAccepted());
        send(HttpMethod.POST, MANAGERS + "/" + manager + "/password-link", owner, null)
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        String second = sentTokens("ana", 2).stream().filter(token -> !token.equals(first)).findFirst().orElseThrow();

        setPassword(first, PASSWORD).andExpect(status().isOk());
        setPassword(second, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LINK"));
    }

    @Test
    void aManagerReachesOnlyTheRoutesForManagers() throws Exception {
        long manager = addManager("Ana", "ana");
        long store = addStore(owner, "Colț", manager);
        String session = managerSession("ana");

        Set<String> refused = new TreeSet<>();
        for (var route : routes.getHandlerMethods().keySet()) {
            for (String path : route.getPatternValues()) {
                for (RequestMethod method : route.getMethodsCondition().getMethods()) {
                    String name = method + " " + path;
                    if (!path.startsWith("/api/company/") || path.startsWith("/api/company/auth/")
                            || ROUTES_FOR_MANAGERS.contains(name)) {
                        continue;
                    }
                    refused.add(name);
                    send(method.asHttpMethod(), path.replaceAll("\\{\\w+}", String.valueOf(store)), session, "{}")
                            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
                }
            }
        }
        assertThat(refused).hasSizeGreaterThanOrEqualTo(10)
                .contains("POST /api/company/stores", "GET /api/company/map/address", "GET /api/company/managers");
        send(HttpMethod.GET, STORES, owner, null).andExpect(jsonPath("$[0].name").value("Colț"));
    }

    @Test
    void aManagerHandlesTheProductsOfTheirStoresOnly() throws Exception {
        long manager = addManager("Ana", "ana");
        long own = addStore(owner, "Al meu", manager);
        long second = addStore(owner, "Tot al meu", manager);
        long other = addStore(owner, "Al altuia", null);
        addCompany("A doua", "adoua");
        long foreign = addStore(logIn(email("adoua"), PASSWORD), "Altă firmă", null);
        String session = managerSession("ana");

        send(HttpMethod.GET, STORES, session, null).andExpect(jsonPath("$[*].name", contains("Al meu", "Tot al meu")));
        upload(session, own).andExpect(status().isOk());
        send(HttpMethod.GET, products(own), session, null).andExpect(jsonPath("$.products[0].name").value("Lapte"));
        send(HttpMethod.POST, products(second) + "/copy?locationVersion=0&from=" + own, session, null)
                .andExpect(status().isOk());

        upload(owner, other).andExpect(status().isOk());
        for (long store : List.of(other, foreign)) {
            upload(session, store).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
            send(HttpMethod.GET, products(store), session, null).andExpect(status().isNotFound());
            send(HttpMethod.GET, products(store) + "/file", session, null).andExpect(status().isNotFound());
            send(HttpMethod.POST, products(store) + "/copy?locationVersion=0&from=" + own, session, null)
                    .andExpect(status().isNotFound());
            send(HttpMethod.POST, products(own) + "/copy?locationVersion=0&from=" + store, session, null)
                    .andExpect(status().isNotFound());
        }
        send(HttpMethod.GET, products(own), owner, null).andExpect(status().isOk());
    }

    @Test
    void aReplacedManagerLosesTheStoreAtOnce() throws Exception {
        long first = addManager("Ana", "ana");
        long next = addManager("Dan", "dan");
        long store = addStore(owner, "Colț", first);
        String session = managerSession("ana");
        upload(session, store).andExpect(status().isOk());

        changeManager(store, next).andExpect(status().isOk())
                .andExpect(jsonPath("$.manager.id").value(next))
                .andExpect(jsonPath("$.manager.name").value("Dan"))
                .andExpect(jsonPath("$.productsOutdated").value(false));
        send(HttpMethod.GET, STORES, session, null).andExpect(jsonPath("$.length()").value(0));
        send(HttpMethod.GET, products(store), session, null).andExpect(status().isNotFound());
        send(HttpMethod.GET, products(store), managerSession("dan"), null)
                .andExpect(jsonPath("$.products.length()").value(1));

        changeManager(store, null).andExpect(status().isOk()).andExpect(jsonPath("$.manager").isEmpty());
        send(HttpMethod.GET, STORES, managerSession("dan"), null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyAManagerOfTheSameCompanyCanHandleAStore() throws Exception {
        addCompany("A doua", "adoua");
        String rival = logIn(email("adoua"), PASSWORD);
        long foreign = read(send(HttpMethod.POST, MANAGERS, rival, manager("Ion", "ion", null))
                .andExpect(status().isCreated()), "$.id", Number.class).longValue();
        long ownAdmin = jdbcTemplate.queryForObject("SELECT id FROM company_accounts WHERE email = ?", Long.class, email("prima"));
        long store = addStore(owner, "Colț", null);

        for (long wrong : List.of(foreign, ownAdmin, 0L)) {
            send(HttpMethod.POST, STORES, owner, store("Altul", wrong, null)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("MANAGER_NOT_FOUND"));
            changeManager(store, wrong).andExpect(status().isNotFound());
        }
        for (String route : List.of("", "/password-link")) {
            send(route.isEmpty() ? HttpMethod.PATCH : HttpMethod.POST, MANAGERS + "/" + foreign + route, owner,
                    manager("Furat", "furat", null)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("MANAGER_NOT_FOUND"));
        }
        send(HttpMethod.GET, MANAGERS, owner, null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aDisabledManagerIsLoggedOutForGood() throws Exception {
        long manager = addManager("Ana", "ana");
        String session = managerSession("ana");

        update(manager, "Ana", "ana", false).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        send(HttpMethod.GET, STORES, session, null).andExpect(status().isUnauthorized());
        tryLogIn("ana", PASSWORD).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        send(HttpMethod.POST, MANAGERS + "/" + manager + "/password-link", owner, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        requestLink("ana", "198.51.100.11").andExpect(status().isAccepted());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM company_password_links WHERE account_id = ?",
                Integer.class, manager)).isZero();

        update(manager, "Ana", "ana", true).andExpect(status().isOk());
        send(HttpMethod.GET, STORES, session, null).andExpect(status().isUnauthorized());
        tryLogIn("ana", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aLinkDoesNotWorkWhileTheAccountOrTheCompanyIsDisabled() throws Exception {
        long manager = addManager("Ana", "ana");
        String token = sentToken("ana");

        update(manager, "Ana", "ana", false).andExpect(status().isOk());
        setPassword(token, PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LINK"));
        update(manager, "Ana", "ana", true).andExpect(status().isOk());
        send(HttpMethod.PATCH, COMPANIES + "/" + companyId, adminToken, "{\"enabled\":false}").andExpect(status().isOk());
        setPassword(token, PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LINK"));

        send(HttpMethod.PATCH, COMPANIES + "/" + companyId, adminToken, "{\"enabled\":true}").andExpect(status().isOk());
        setPassword(token, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void theManagersOfADisabledCompanyAreLoggedOutForGood() throws Exception {
        addManager("Ana", "ana");
        String session = managerSession("ana");

        for (String enabled : List.of("false", "true")) {
            send(HttpMethod.PATCH, COMPANIES + "/" + companyId, adminToken, "{\"enabled\":" + enabled + "}")
                    .andExpect(status().isOk());
            send(HttpMethod.GET, STORES, session, null).andExpect(status().isUnauthorized());
        }
        tryLogIn("ana", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void aNewEmailGetsANewLinkAndTheOldOnesStopWorking() throws Exception {
        long manager = addManager("Ana", "ana");
        String oldLink = sentToken("ana");
        String session = managerSession("ana");
        long store = addStore(owner, "Colț", manager);

        update(manager, "Dan", "dan", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("dan")))
                .andExpect(jsonPath("$.passwordSet").value(false));
        send(HttpMethod.GET, STORES, session, null).andExpect(status().isUnauthorized());
        tryLogIn("ana", PASSWORD).andExpect(status().isUnauthorized());
        tryLogIn("dan", PASSWORD).andExpect(status().isUnauthorized());
        setPassword(oldLink, PASSWORD).andExpect(status().isBadRequest());

        String next = managerSession("dan");
        send(HttpMethod.GET, STORES, next, null).andExpect(jsonPath("$[0].id").value(store));
    }

    @Test
    void aWrongEmailCanBeCorrectedEvenAfterTheManagerAskedForALink() throws Exception {
        long manager = addManager("Ana", "gresit");
        requestLink("ana", "198.51.100.13").andExpect(status().isAccepted());

        update(manager, "Ana", "ana", null).andExpect(status().isOk());
        setPassword(sentToken("ana"), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void theGeneralAdminSeesTheManagersOfEachCompany() throws Exception {
        addManager("Dan", "dan");
        long ana = addManager("Ana", "ana");
        long second = addCompany("A doua", "adoua");

        send(HttpMethod.GET, COMPANIES + "/" + companyId + "/managers", adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("Ana", "Dan")))
                .andExpect(jsonPath("$[0].id").value(ana))
                .andExpect(jsonPath("$[0].email").value(email("ana")));
        send(HttpMethod.GET, COMPANIES + "/" + second + "/managers", adminToken, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        send(HttpMethod.GET, COMPANIES + "/999999/managers", adminToken, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPANY_NOT_FOUND"));
        send(HttpMethod.GET, COMPANIES + "/" + companyId + "/managers", owner, null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aDisabledManagerGetsTheLinkForANewEmailOnlyAfterBeingActiveAgain() throws Exception {
        long manager = addManager("Ana", "ana");
        update(manager, "Ana", "noua", false).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordSet").value(false));
        verify(sender, never()).send(eq(email("noua")), anyString(), anyString(), anyString());

        update(manager, "Ana", "noua", true).andExpect(status().isOk());
        send(HttpMethod.POST, MANAGERS + "/" + manager + "/password-link", owner, null).andExpect(status().isAccepted());
        setPassword(sentToken("noua"), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void nothingIsSavedWhenTheEmailCannotBeSent() throws Exception {
        long manager = addManager("Dan", "dan");
        doThrow(new ApiException(ErrorCode.EMAIL_UNAVAILABLE)).when(sender)
                .send(anyString(), anyString(), anyString(), anyString());

        send(HttpMethod.POST, MANAGERS, owner, manager("Ana", "ana", null)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("EMAIL_UNAVAILABLE"));
        update(manager, "Dan", "alt-dan", null).andExpect(status().isServiceUnavailable());
        send(HttpMethod.GET, MANAGERS, owner, null).andExpect(jsonPath("$[*].email", contains(email("dan"))));
        for (int i = 0; i < 2; i++) {
            send(HttpMethod.POST, MANAGERS + "/" + manager + "/password-link", owner, null)
                    .andExpect(status().isServiceUnavailable());
        }
        requestLink("prima", "198.51.100.14").andExpect(status().isAccepted());
    }

    @Test
    void theGeneralAdminCorrectsTheEmailOfACompany() throws Exception {
        send(HttpMethod.PUT, COMPANIES + "/" + companyId + "/email", adminToken, "{\"email\":\"" + email("corect") + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("corect")))
                .andExpect(jsonPath("$.passwordSet").value(false));
        setPassword(sentToken("corect"), PASSWORD).andExpect(status().isOk());
        send(HttpMethod.GET, "/api/company/me", owner, null).andExpect(status().isUnauthorized());

        for (HttpStatus expected : List.of(HttpStatus.ACCEPTED, HttpStatus.TOO_MANY_REQUESTS)) {
            send(HttpMethod.POST, COMPANIES + "/" + companyId + "/password-link", adminToken, null)
                    .andExpect(status().is(expected.value()));
        }
        send(HttpMethod.POST, COMPANIES + "/0/password-link", adminToken, null).andExpect(status().isNotFound());
        send(HttpMethod.PUT, COMPANIES + "/0/email", adminToken, "{\"email\":\"a@example.com\"}").andExpect(status().isNotFound());
        send(HttpMethod.POST, COMPANIES + "/" + companyId + "/password-link", owner, null).andExpect(status().isUnauthorized());
    }

    @Test
    void oneCompanyIsListedOnceHoweverManyManagersItHas() throws Exception {
        addManager("Ana", "ana");
        addManager("Dan", "dan");

        send(HttpMethod.GET, COMPANIES, adminToken, null)
                .andExpect(jsonPath("$[?(@.id == " + companyId + ")].email", contains(email("prima"))));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"-,ana@example.com,-,INVALID_MANAGER", "Ana,-,-,INVALID_EMAIL",
            "Ana,fara-arond,-,INVALID_EMAIL", "Ana,ana@example.com,12,INVALID_PHONE", "Ana,ana@example.com,abcdefgh,INVALID_PHONE"})
    void aManagerNeedsANameAndAnEmail(String name, String email, String phone, String code) throws Exception {
        String body = "{\"name\":" + quoted(name) + ",\"email\":" + quoted(email) + ",\"phone\":" + quoted(phone) + "}";

        send(HttpMethod.POST, MANAGERS, owner, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void onlyTheGivenValuesOfAManagerChange() throws Exception {
        long manager = read(send(HttpMethod.POST, MANAGERS, owner, manager("Ana", "ana", "0722 000 000")), "$.id",
                Number.class).longValue();
        String session = managerSession("ana");
        String path = MANAGERS + "/" + manager;

        send(HttpMethod.PATCH, path, owner, "{\"name\":\"Ana Pop\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Pop"))
                .andExpect(jsonPath("$.phone").value("0722 000 000"))
                .andExpect(jsonPath("$.email").value(email("ana")))
                .andExpect(jsonPath("$.passwordSet").value(true));
        send(HttpMethod.PATCH, path, owner, "{\"phone\":\"\"}").andExpect(jsonPath("$.phone").isEmpty())
                .andExpect(jsonPath("$.name").value("Ana Pop"));
        send(HttpMethod.PATCH, path, owner, "{\"name\":\" \"}").andExpect(jsonPath("$.code").value("INVALID_MANAGER"));
        send(HttpMethod.GET, STORES, session, null).andExpect(status().isOk());
        send(HttpMethod.PATCH, path, owner, "{\"enabled\":false}").andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.email").value(email("ana")));
    }

    @Test
    void anEmailBelongsToOneAccountOnly() throws Exception {
        long manager = addManager("Ana", "ana");
        addManager("Dan", "dan");

        for (String used : List.of("prima", "ana")) {
            send(HttpMethod.POST, MANAGERS, owner, manager("Copie", used, null)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
        }
        update(manager, "Ana", "dan", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
        send(HttpMethod.GET, MANAGERS, owner, null).andExpect(jsonPath("$[*].email", contains(email("ana"), email("dan"))));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void withoutEmailsOnlyACompanyWithAPasswordCanBeAdded(boolean isSwitchedOff) throws Exception {
        if (isSwitchedOff) {
            setEmails(false);
        } else {
            when(sender.isConfigured()).thenReturn(false);
        }
        String code = isSwitchedOff ? "FEATURE_DISABLED" : "EMAIL_UNAVAILABLE";

        send(HttpMethod.POST, MANAGERS, owner, manager("Ana", "ana", null)).andExpect(jsonPath("$.code").value(code));
        send(HttpMethod.POST, COMPANIES, adminToken, "{\"name\":\"Fără\",\"email\":\"" + email("fara") + "\"}")
                .andExpect(jsonPath("$.code").value(code));
        requestLink("prima", "198.51.100.12").andExpect(jsonPath("$.code").value(code));
        send(HttpMethod.GET, MANAGERS, owner, null).andExpect(jsonPath("$.length()").value(0));
        addCompany("Cu parolă", "cu");
        logIn(email("cu"), PASSWORD);
    }

    private long addCompany(String name, String user) throws Exception {
        long id = read(send(HttpMethod.POST, COMPANIES, adminToken, "{\"name\":\"" + name + "\",\"email\":\"" + email(user)
                + "\",\"password\":\"" + PASSWORD + "\"}").andExpect(status().isCreated()), "$.id", Number.class).longValue();
        companyIds.add(id);
        return id;
    }

    private long addManager(String name, String user) throws Exception {
        return read(send(HttpMethod.POST, MANAGERS, owner, manager(name, user, null))
                .andExpect(status().isCreated()), "$.id", Number.class).longValue();
    }

    private long addStore(String session, String name, Long manager) throws Exception {
        return read(send(HttpMethod.POST, STORES, session, store(name, manager, null))
                .andExpect(status().isCreated()), "$.id", Number.class).longValue();
    }

    private ResultActions changeManager(long store, Long manager) throws Exception {
        int version = jdbcTemplate.queryForObject("SELECT version FROM stores WHERE id = ?", Integer.class, store);
        return send(HttpMethod.PUT, STORES + "/" + store, owner, store("Colț", manager, version));
    }

    private ResultActions update(long manager, String name, String user, Boolean enabled) throws Exception {
        return send(HttpMethod.PATCH, MANAGERS + "/" + manager, owner, "{\"name\":\"" + name + "\",\"email\":\""
                + email(user) + "\",\"enabled\":" + enabled + "}");
    }

    private String managerSession(String user) throws Exception {
        if (tryLogIn(user, PASSWORD).andReturn().getResponse().getStatus() != 200) {
            setPassword(sentToken(user), PASSWORD).andExpect(status().isOk());
        }
        return logIn(email(user), PASSWORD);
    }

    private String logIn(String email, String password) throws Exception {
        return read(tryLogInAs(email, password).andExpect(status().isOk()), "$.token");
    }

    private ResultActions tryLogIn(String user, String password) throws Exception {
        return tryLogInAs(email(user), password);
    }

    private ResultActions tryLogInAs(String email, String password) throws Exception {
        return send(HttpMethod.POST, LOGIN, null, "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private ResultActions setPassword(String token, String password) throws Exception {
        return send(HttpMethod.POST, SET_PASSWORD, null, "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}");
    }

    private ResultActions requestLink(String user, String ip) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, REQUEST_LINK).header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email(user) + "\"}"));
    }

    private ResultActions upload(String session, long store) throws Exception {
        return mockMvc.perform(request(HttpMethod.PUT, products(store) + "?locationVersion=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + session)
                .contentType("text/csv").content("nume;stoc\nLapte;9"));
    }

    private String products(long store) {
        return STORES + "/" + store + "/products";
    }

    private String sentToken(String user) {
        return sentTokens(user, 1).getFirst();
    }

    private String sentToken(String user, String subject) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(5000)).send(eq(email(user)), eq(subject), text.capture(), anyString());
        return tokenIn(text.getValue());
    }

    private List<String> sentTokens(String user, int count) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(sender, timeout(5000).times(count)).send(eq(email(user)), anyString(), text.capture(), anyString());
        return text.getAllValues().stream().map(this::tokenIn).toList();
    }

    private String tokenIn(String text) {
        Matcher link = LINK.matcher(text);
        assertThat(link.find()).as(text).isTrue();
        return link.group(1);
    }

    private Duration lifetime(String user) {
        Instant expiresAt = jdbcTemplate.queryForObject("SELECT l.expires_at FROM company_password_links l "
                + "JOIN company_accounts a ON a.id = l.account_id WHERE a.email = ?", OffsetDateTime.class, email(user)).toInstant();
        return Duration.between(Instant.now(), expiresAt);
    }

    private String manager(String name, String user, String phone) {
        return "{\"name\":\"" + name + "\",\"email\":\"" + email(user) + "\",\"phone\":" + quoted(phone) + "}";
    }

    private String store(String name, Long manager, Integer version) {
        return "{\"name\":\"" + name + "\",\"address\":\"Str. Mare 1\",\"latitude\":44.45,\"longitude\":26.07,"
                + "\"managerId\":" + manager + ",\"version\":" + version + "}";
    }

    private String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private String email(String user) {
        return user + "-" + testId + "@example.com";
    }

    private void setEmails(boolean enabled) {
        jdbcTemplate.update("UPDATE app_settings SET setting_value = ? WHERE setting_key = 'account.emails-enabled'",
                String.valueOf(enabled));
    }

    private String read(ResultActions answer, String path) throws Exception {
        return read(answer, path, String.class);
    }

    private <T> T read(ResultActions answer, String path, Class<T> type) throws Exception {
        return type.cast(JsonPath.read(answer.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), path));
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
