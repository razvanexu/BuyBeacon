package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.ShoppingListItemDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.dto.StoreProductDto;
import com.buybeacon.backend.entity.ShoppingListItem;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.StoreRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.AppSettingsService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.ShoppingListService;
import com.buybeacon.backend.service.StoreAdminService;
import com.buybeacon.backend.service.StoreProductService;
import com.buybeacon.backend.service.StoreService;
import com.buybeacon.backend.service.WebSearchService;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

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
    private StoreProductService storeProductService;
    @Autowired
    private HikariDataSource dataSource;
    @Autowired
    private StoreAdminService storeAdminService;
    @Autowired
    private ShoppingListService shoppingListService;
    @Autowired
    private ShoppingListItemRepository itemRepository;
    @Autowired
    private StoreRepository storeRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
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
    void aSlowUploadDoesNotHoldADatabaseConnection() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        AtomicInteger connections = new AtomicInteger(-1);
        InputStream file = new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8)) {
            @Override
            public synchronized int read(byte[] target, int offset, int length) {
                connections.compareAndSet(-1, dataSource.getHikariPoolMXBean().getActiveConnections());
                return super.read(target, offset, length);
            }
        };

        assertThat(storeProductService.replaceProducts(session, store.id(), store.locationVersion(), file).products()).isEqualTo(1);
        assertThat(connections).hasValue(0);
    }

    @Test
    void anUploadIsRejectedIfTheStoreMovesWhileTheFileIsRead() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        InputStream file = new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8)) {
            private boolean moved;

            @Override
            public synchronized int read(byte[] target, int offset, int length) {
                if (!moved) {
                    moved = true;
                    StoreDto changed = storeService.updateStore(session, store.id(), new SaveStoreRequestDto(
                            "Colț", "Alt loc 2", 44.5, 26.1, null, store.version()));
                    assertThat(approves(changed)).isTrue();
                }
                return super.read(target, offset, length);
            }
        };

        assertThatThrownBy(() -> storeProductService.replaceProducts(session, store.id(), store.locationVersion(), file))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.STORE_CHANGED));
        assertThat(storeProductService.getProducts(session, store.id())).isEmpty();
    }

    @Test
    void aShopChosenDuringItsApprovalGetsTheMapId() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        assertThat(approves(store)).isTrue();
        StoreDto linked = storeService.updateStore(session, store.id(), new SaveStoreRequestDto(
                store.name(), store.address(), store.latitude(), store.longitude(), shopId, currentVersion(session)));
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<ShoppingListItemDto> choice = transactionTemplate.execute(status -> {
                assertThat(approves(linked)).isTrue();
                Future<ShoppingListItemDto> started = executor.submit(
                        () -> shoppingListService.setTargetShop(admin.getId(), itemId, "store:" + store.id()));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThat(choice.get(10, TimeUnit.SECONDS).targetShop().shopId()).isEqualTo(shopId);
        }
        assertThat(shoppingListService.getItems(admin.getId()).getFirst().targetShop().shopId()).isEqualTo(shopId);
    }

    @Test
    void aShopChosenByItsOldMapIdDuringARelinkGetsTheNewOne() throws Exception {
        String oldShopId = "place:old-" + testId;
        String newShopId = "place:new-" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(oldShopId));
        assertThat(approves(store)).isTrue();
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, oldShopId);
        StoreDto linked = storeService.updateStore(session, store.id(), new SaveStoreRequestDto(store.name(),
                store.address(), store.latitude(), store.longitude(), newShopId, currentVersion(session)));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<ShoppingListItemDto> choice = transactionTemplate.execute(status -> {
                assertThat(approves(linked)).isTrue();
                Future<ShoppingListItemDto> started = executor.submit(
                        () -> shoppingListService.setTargetShop(admin.getId(), second, oldShopId));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThat(choice.get(10, TimeUnit.SECONDS).targetShop().shopId()).isEqualTo(newShopId);
        }
    }

    @Test
    void aShopChosenWhileItsStoreIsDeletedStaysAMapShop() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        assertThat(approves(store)).isTrue();
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, shopId);
        storeService.updateStore(session, store.id(), new SaveStoreRequestDto("Alt nume",
                store.address(), store.latitude(), store.longitude(), shopId, currentVersion(session)));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<ShoppingListItemDto> choice = transactionTemplate.execute(status -> {
                storeService.deleteStore(session, store.id(), currentVersion(session));
                entityManager.flush();
                Future<ShoppingListItemDto> started = executor.submit(
                        () -> shoppingListService.setTargetShop(admin.getId(), second, shopId));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThat(choice.get(10, TimeUnit.SECONDS).targetShop().shopId()).isEqualTo(shopId);
        }
    }

    @Test
    void aShopChosenWhileItsStoreIsRejectedIsReadFromTheMap() throws Exception {
        String shopId = "place:" + testId;
        when(googlePlacesClient.findPlace(testId)).thenReturn(Optional.of(new Place(testId, "Harta", 44.4, 26.0)));
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        assertThat(approves(store)).isTrue();
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();

        Future<ShoppingListItemDto> choice = chooseDuring(itemId, shopId, () -> storeAdminService.reviewStore(
                admin.getId(), store.id(), StoreStatus.REJECTED, "Alt loc", currentVersion(session)));

        assertThat(choice.get().targetShop().shopId()).isEqualTo(shopId);
        assertThat(choice.get().targetShop().name()).isEqualTo("Harta");
    }

    @Test
    void aStoreThatIsNotOnTheMapCannotBeChosenWhileItsCompanyIsDisabled() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        assertThat(approves(store)).isTrue();
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        String shopId = "store:" + store.id();
        shoppingListService.setTargetShop(admin.getId(), first, shopId);

        Future<ShoppingListItemDto> choice = chooseDuring(second, shopId, () -> companyAdminService.updateCompany(
                admin.getId(), companyIds.getLast(), null, false, null, null));

        assertThatThrownBy(choice::get).cause().isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(ErrorCode.SHOP_NOT_FOUND));
        assertThat(shoppingListService.getItems(admin.getId())).allMatch(item -> item.targetShop() == null);
    }

    @Test
    void anotherShopCanBeChosenWhileTheOldOneIsRejected() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto oldStore = storeService.addStore(session, storeRequest(null));
        StoreDto newStore = storeService.addStore(session, storeRequest(null));
        assertThat(approves(oldStore)).isTrue();
        assertThat(approves(newStore)).isTrue();
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        shoppingListService.setTargetShop(admin.getId(), itemId, "store:" + oldStore.id());

        Future<ShoppingListItemDto> choice = chooseDuring(itemId, "store:" + newStore.id(),
                () -> storeAdminService.reviewStore(admin.getId(), oldStore.id(), StoreStatus.REJECTED, "Alt loc",
                        currentVersion(session)));

        assertThat(choice.get().targetShop().shopId()).isEqualTo("store:" + newStore.id());
        assertThat(shoppingListService.getItems(admin.getId()).getFirst().targetShop().name())
                .isEqualTo(newStore.name());
    }

    @Test
    void aStoreApprovedBetweenTheTwoAttemptsIsChosen() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        assertThat(approves(store)).isTrue();
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        when(googlePlacesClient.findPlace(testId)).thenAnswer(call -> {
            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                assertThat(resultOf(executor.submit(
                        () -> approves(storeService.getStores(session).getFirst())))).isTrue();
            }
            return Optional.of(new Place(testId, "Harta", 44.4, 26.0));
        });

        Future<ShoppingListItemDto> choice = duringChange(
                () -> storeService.updateStore(session, store.id(), new SaveStoreRequestDto("Alt nume",
                        store.address(), store.latitude(), store.longitude(), shopId, currentVersion(session))),
                () -> withOneSession(() -> shoppingListService.setTargetShop(admin.getId(), itemId, shopId)));

        assertThat(choice.get().targetShop().name()).isEqualTo("Alt nume");
    }

    @Test
    void storesAreAlwaysLockedInTheSameOrder() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto lower = storeService.addStore(session, storeRequest(shopId));
        assertThat(approves(lower)).isTrue();
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, shopId);
        storeService.updateStore(session, lower.id(), new SaveStoreRequestDto(lower.name(), lower.address(),
                lower.latitude(), lower.longitude(), "place:new-" + testId, currentVersion(session)));
        StoreDto higher = storeService.addStore(session, storeRequest(shopId));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<ShoppingListItemDto> choice = transactionTemplate.execute(status -> {
                storeRepository.findByIdForUpdate(lower.id());
                Future<ShoppingListItemDto> started = executor.submit(
                        () -> shoppingListService.setTargetShop(admin.getId(), second, shopId));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                assertThat(storeRepository.findByIdForUpdate(higher.id())).isPresent();
                return started;
            });
            assertThat(choice.get(10, TimeUnit.SECONDS).targetShop().shopId()).isEqualTo(shopId);
        }
    }

    private <T> T withOneSession(Callable<T> action) throws Exception {
        EntityManager requestSession = entityManagerFactory.createEntityManager();
        TransactionSynchronizationManager.bindResource(entityManagerFactory, new EntityManagerHolder(requestSession));
        try {
            return action.call();
        } finally {
            TransactionSynchronizationManager.unbindResource(entityManagerFactory);
            requestSession.close();
        }
    }

    private Future<ShoppingListItemDto> chooseDuring(long itemId, String shopId, Runnable change) {
        return duringChange(change, () -> shoppingListService.setTargetShop(admin.getId(), itemId, shopId));
    }

    private Future<ShoppingListItemDto> duringChange(Runnable change, Callable<ShoppingListItemDto> choice) {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return transactionTemplate.execute(status -> {
                change.run();
                entityManager.flush();
                Future<ShoppingListItemDto> started = executor.submit(choice);
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
        }
    }

    @Test
    void anotherChangeOfTheProductDoesNotBringBackTheOldShopId() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        assertThat(approves(store)).isTrue();
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        shoppingListService.setTargetShop(admin.getId(), itemId, "store:" + store.id());
        StoreDto linked = storeService.updateStore(session, store.id(), new SaveStoreRequestDto(
                store.name(), store.address(), store.latitude(), store.longitude(), shopId, currentVersion(session)));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(status -> {
                ShoppingListItem item = itemRepository.findById(itemId).orElseThrow();
                assertThat(resultOf(executor.submit(() -> approves(linked)))).isTrue();
                item.setResolved(true);
            });
        }

        ShoppingListItemDto saved = shoppingListService.getItems(admin.getId()).getFirst();
        assertThat(saved.resolved()).isTrue();
        assertThat(saved.targetShop().shopId()).isEqualTo(shopId);
    }

    private <T> T resultOf(Future<T> future) {
        try {
            return future.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int currentVersion(CompanySession session) {
        return storeService.getStores(session).getFirst().version();
    }

    @Test
    void aSlowOlderUploadDoesNotReplaceANewerOne() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        InputStream slowFile = new ByteArrayInputStream("nume\nLapte vechi".getBytes(StandardCharsets.UTF_8)) {
            private boolean newerUploaded;

            @Override
            public synchronized int read(byte[] target, int offset, int length) {
                if (!newerUploaded) {
                    newerUploaded = true;
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
                    storeProductService.replaceProducts(session, store.id(), store.locationVersion(),
                            new ByteArrayInputStream("nume\nLapte nou".getBytes(StandardCharsets.UTF_8)));
                }
                return super.read(target, offset, length);
            }
        };

        assertThatThrownBy(() -> storeProductService.replaceProducts(
                session, store.id(), store.locationVersion(), slowFile))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.NEWER_PRODUCTS_UPLOADED));
        assertThat(storeProductService.getProducts(session, store.id()))
                .extracting(StoreProductDto::name).containsExactly("Lapte nou");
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
                session -> storeProductService.replaceProducts(
                        session, store.id(), store.locationVersion(), new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8))),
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
        companyAdminService.updateCompany(admin.getId(), companyIds.getFirst(), null, enabled, password, null);
    }

    private void setLimit(int limit) {
        appSettingsService.updateSettings(admin.getId(),
                new AppSettingsDto(null, null, null, null, null, null, null, limit, null, null));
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
