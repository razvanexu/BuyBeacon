package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.CompanyAuthService;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.PhysicalStoreDiscoveryService;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.connection-timeout=2000"})
@AutoConfigureMockMvc
class ConnectionUseIntegrationTest {

    private static final String PASSWORD = "parola-buna";
    private static final List<String> SEARCH_COUNTERS = List.of("places_category_usage", "external_api_usage");
    private static final String PLACE = "\"latitude\":44.45,\"longitude\":26.07}";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private AccountService accountService;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private CompanyAuthService companyAuthService;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HikariDataSource dataSource;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PhysicalStoreDiscoveryService physicalStoreDiscoveryService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private long adminId;
    private String admin;
    private CompanyDto company;

    @BeforeEach
    void leaveOneConnection() throws InterruptedException {
        dataSource.setMinimumIdle(1);
        dataSource.setMaximumPoolSize(1);
        while (dataSource.getHikariPoolMXBean().getTotalConnections() > 1) {
            dataSource.getHikariPoolMXBean().softEvictConnections();
            Thread.sleep(50);
        }
    }

    @BeforeEach
    void createAccounts() {
        String name = UUID.randomUUID().toString();
        var account = accountService.create(name + "@example.com", PASSWORD, UserRole.ADMIN);
        adminId = account.getId();
        admin = jwtTokenService.issueToken(account).token();
        company = companyAdminService.createCompany(adminId, "Firma", name + "@firma.example.com", PASSWORD);
    }

    @AfterEach
    void deleteAccounts() {
        companyRepository.deleteById(company.id());
        userRepository.deleteById(adminId);
        SEARCH_COUNTERS.forEach(table -> jdbcTemplate.update("DELETE FROM " + table));
    }

    @Test
    void everyRequestNeedsOnlyOneConnectionAtATime() throws Exception {
        String owner = companyAuthService.login(company.email(), PASSWORD, "198.51.100.9").token();
        long store = id(send(HttpMethod.POST, "/api/company/stores", owner,
                "{\"name\":\"Colț\",\"address\":\"Str. Mare 1\"," + PLACE).andExpect(status().isCreated()));
        send(HttpMethod.GET, "/api/admin/stores", admin, "").andExpect(status().isOk());
        send(HttpMethod.PATCH, "/api/admin/stores/" + store + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":0}").andExpect(status().isOk());
        mockMvc.perform(request(HttpMethod.PUT, "/api/company/stores/" + store + "/products?locationVersion=0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner)
                .contentType("text/csv").content("nume;stoc\nLapte Zuzu 1L;9")).andExpect(status().isOk());
        String key = json.readTree(send(HttpMethod.POST, "/api/company/stores/" + store + "/api-key", owner, "")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("key").asString();
        mockMvc.perform(request(HttpMethod.PUT, "/api/store/products").header("X-Api-Key", key)
                .contentType("text/csv").content("nume;stoc\nLapte Zuzu 1L;9")).andExpect(status().isOk());
        send(HttpMethod.GET, "/api/company/stores", owner, "").andExpect(status().isOk());
        send(HttpMethod.GET, "/api/company/stores/" + store + "/products", owner, "").andExpect(status().isOk());

        for (String token : new String[]{null, admin}) {
            send(HttpMethod.POST, "/api/shops/stock", token,
                    "{\"products\":[\"lapte 1L\"],\"shopIds\":[\"store:" + store + "\"]," + PLACE)
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].availability['lapte 1L']").value("IN_STOCK"));
            send(HttpMethod.POST, "/api/shops/find", token, "{\"products\":[\"lapte\",\"paine\"]," + PLACE)
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].availability.lapte").value("IN_STOCK"));
            send(HttpMethod.GET, "/api/products/category?product=lapte 1L", token, "").andExpect(status().isOk());
        }

        long item = id(send(HttpMethod.POST, "/api/me/list", admin, "{\"name\":\"lapte\"}").andExpect(status().isCreated()));
        send(HttpMethod.PUT, "/api/me/list/" + item + "/target-shop", admin, "{\"shopId\":\"store:" + store + "\"}")
                .andExpect(status().isOk());
        send(HttpMethod.GET, "/api/me/list", admin, "").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].targetShop.shopId").value("store:" + store));
        send(HttpMethod.GET, "/api/admin/companies", admin, "").andExpect(status().isOk());
        send(HttpMethod.PATCH, "/api/admin/companies/" + company.id(), admin, "{\"stockDays\":30}").andExpect(status().isOk());
    }

    @Test
    void theSessionIsNotKeptOpenForTheWholeRequest() throws Exception {
        assertThat(Files.readString(Path.of("src/main/resources/application.properties")))
                .contains("spring.jpa.open-in-view=false");
    }

    private long id(ResultActions answer) throws Exception {
        return json.readTree(answer.andReturn().getResponse().getContentAsString()).path("id").asLong();
    }

    private ResultActions send(HttpMethod method, String path, String token, String body) throws Exception {
        var request = request(method, path).contentType(MediaType.APPLICATION_JSON).content(body);
        return mockMvc.perform(token == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
