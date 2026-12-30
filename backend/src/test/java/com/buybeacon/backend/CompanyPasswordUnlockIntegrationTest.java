package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.CompanyAuthService;
import com.buybeacon.backend.service.LoginAttemptLimiter;
import com.buybeacon.backend.service.PasswordCheck;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class CompanyPasswordUnlockIntegrationTest {

    private static final long ADMIN_ID = 1;
    private static final String PASSWORD = "parola-buna";
    private static final String NEW_PASSWORD = "parola-noua";
    private static final String CLIENT = "203.0.113.90";

    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private CompanyAuthService companyAuthService;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private LoginAttemptLimiter loginAttemptLimiter;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private CompanyDto company;

    @BeforeEach
    void createLockedCompany() {
        company = companyAdminService.createCompany(
                ADMIN_ID, "Blocată", "blocata-" + UUID.randomUUID() + "@example.com", PASSWORD);
        int client = 0;
        while (loginAttemptLimiter.tryAcquire(PasswordCheck.COMPANY_LOGIN, company.email(), "lock-" + client)) {
            client++;
        }
    }

    @AfterEach
    void deleteCompany() {
        companyRepository.deleteById(company.id());
    }

    @Test
    void savedPasswordUnlocksTheLogin() {
        assertLoginFails(PASSWORD, ErrorCode.TOO_MANY_ATTEMPTS);

        setNewPassword();

        assertThat(companyAuthService.login(company.email(), NEW_PASSWORD, CLIENT).token()).isNotEmpty();
        assertLoginFails(PASSWORD, ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void passwordThatIsNotSavedKeepsTheLoginLocked() {
        transactionTemplate.executeWithoutResult(status -> {
            setNewPassword();
            status.setRollbackOnly();
        });

        assertLoginFails(PASSWORD, ErrorCode.TOO_MANY_ATTEMPTS);
    }

    private void setNewPassword() {
        companyAdminService.updateCompany(ADMIN_ID, company.id(), null, null, NEW_PASSWORD, null);
    }

    private void assertLoginFails(String password, ErrorCode code) {
        assertThatThrownBy(() -> companyAuthService.login(company.email(), password, CLIENT))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
