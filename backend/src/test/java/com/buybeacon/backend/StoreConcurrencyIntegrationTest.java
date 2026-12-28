package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.AppSettingsService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.StoreAdminService;
import com.buybeacon.backend.service.StoreService;
import com.buybeacon.backend.service.WebSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class StoreConcurrencyIntegrationTest {

    private static final String PASSWORD = "parola-buna";

    @Autowired
    private AccountService accountService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private CompanyAccountRepository companyAccountRepository;
    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private StoreService storeService;
    @Autowired
    private StoreAdminService storeAdminService;
    @Autowired
    private AppSettingsService appSettingsService;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;

    private final String testId = UUID.randomUUID().toString();
    private final List<Long> companyIds = new ArrayList<>();
    private User admin;
    private int previousLimit;

    @BeforeEach
    void createAdmin() {
        previousLimit = appSettingsService.getSettings().companyMaxStores();
        admin = accountService.create("admin-" + testId + "@example.com", PASSWORD, UserRole.ADMIN);
    }

    @AfterEach
    void deleteOnlyWhatThisTestCreated() {
        setLimit(previousLimit);
        companyRepository.deleteAllById(companyIds);
        userRepository.deleteById(admin.getId());
    }

    @Test
    void simultaneousRequestsRespectTheStoreLimit() throws Exception {
        setLimit(2);
        long accountId = createAccount("prima");
        Callable<Boolean> add = () -> succeeds(() -> storeService.addStore(session(accountId), storeRequest(null)));

        assertThat(successes(Collections.nCopies(6, add))).isEqualTo(2);
        assertThat(storeService.getStores(session(accountId))).hasSize(2);
    }

    @Test
    void simultaneousApprovalsLeaveOneHolderOfAMapShop() throws Exception {
        String shopId = "place:" + testId;
        long first = createAccount("prima");
        long second = createAccount("adoua");
        StoreDto store = storeService.addStore(session(first), storeRequest(shopId));
        StoreDto rival = storeService.addStore(session(second), storeRequest(shopId));

        assertThat(successes(List.of(() -> approves(store), () -> approves(rival)))).isEqualTo(1);
        assertThat(List.of(storeService.getStores(session(first)).getFirst(),
                storeService.getStores(session(second)).getFirst()))
                .filteredOn(saved -> saved.status() == StoreStatus.APPROVED).hasSize(1);
    }

    @Test
    void changesWaitingForACompanyBeingDisabledAreRejected() throws Exception {
        assertWaitingChangesAreRejected(() -> updateCompany(false, null));
    }

    @Test
    void changesWaitingForANewPasswordAreRejected() throws Exception {
        assertWaitingChangesAreRejected(() -> updateCompany(null, "parola-noua"));
    }

    private void assertWaitingChangesAreRejected(Runnable revocation) throws Exception {
        long accountId = createAccount("prima");
        storeService.addStore(session(accountId), storeRequest(null));
        StoreDto store = storeService.getStores(session(accountId)).getFirst();
        List<Consumer<CompanySession>> changes = List.of(
                session -> storeService.addStore(session, storeRequest(null)),
                session -> storeService.updateStore(session, store.id(), storeRequest("place:" + testId)),
                session -> storeService.deleteStore(session, store.id(), store.version()));

        for (Consumer<CompanySession> change : changes) {
            updateCompany(true, null);
            CompanySession session = session(accountId);
            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                Future<?> waiting = transactionTemplate.execute(status -> {
                    revocation.run();
                    companyRepository.flush();
                    Future<?> started = executor.submit(() -> change.accept(session));
                    assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS))
                            .isInstanceOf(TimeoutException.class);
                    return started;
                });
                assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS)).cause()
                        .isInstanceOfSatisfying(ApiException.class,
                                e -> assertThat(e.getCode()).isEqualTo(ErrorCode.LOGIN_REQUIRED));
            }
        }
        assertThat(storeService.getStores(session(accountId))).containsExactly(store);
    }

    private long createAccount(String name) {
        CompanyDto company = companyAdminService.createCompany(
                admin.getId(), name, name + "-" + testId + "@example.com", PASSWORD);
        companyIds.add(company.id());
        return companyAccountRepository.findByCompanyId(company.id()).orElseThrow().getId();
    }

    private CompanySession session(long accountId) {
        return new CompanySession(accountId, companyAccountRepository.findTokenVersion(accountId).orElseThrow());
    }

    private void updateCompany(Boolean enabled, String password) {
        companyAdminService.updateCompany(admin.getId(), companyIds.getFirst(), null, enabled, password);
    }

    private void setLimit(int limit) {
        appSettingsService.updateSettings(admin.getId(),
                new AppSettingsDto(null, null, null, null, null, null, null, limit));
    }

    private int successes(List<Callable<Boolean>> tasks) throws Exception {
        int succeeded = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            for (Future<Boolean> result : executor.invokeAll(tasks)) {
                succeeded += result.get() ? 1 : 0;
            }
        }
        return succeeded;
    }

    private boolean approves(StoreDto store) {
        return succeeds(() -> storeAdminService.reviewStore(
                admin.getId(), store.id(), StoreStatus.APPROVED, null, store.version()));
    }

    private boolean succeeds(Runnable action) {
        try {
            action.run();
            return true;
        } catch (ApiException e) {
            return false;
        }
    }

    private SaveStoreRequestDto storeRequest(String shopId) {
        return new SaveStoreRequestDto("Colț", "Str. Mare 1", 44.45, 26.07, shopId, 0);
    }
}
