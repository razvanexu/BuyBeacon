package com.buybeacon.backend;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.client.Place;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.ShoppingListItemDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.dto.StoreProductDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.ShoppingListItem;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyPasswordLinkRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.StoreRepository;
import com.buybeacon.backend.repository.UserRepository;
import com.buybeacon.backend.service.AccountService;
import com.buybeacon.backend.service.CompanyAccountService;
import com.buybeacon.backend.service.CompanyAdminService;
import com.buybeacon.backend.service.EmailSender;
import com.buybeacon.backend.service.MapShopFinder;
import com.buybeacon.backend.service.ShoppingListService;
import com.buybeacon.backend.service.StoreAdminService;
import com.buybeacon.backend.service.StoreApiKeyService;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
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
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;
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
    private CompanyAccountService companyAccountService;
    @Autowired
    private CompanyPasswordLinkRepository linkRepository;
    @Autowired
    private StoreService storeService;
    @Autowired
    private StoreProductService storeProductService;
    @Autowired
    private StoreApiKeyService apiKeyService;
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
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;
    @MockitoBean
    private MapShopFinder mapShopFinder;
    @MockitoBean
    private EmailSender emailSender;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final String testId = UUID.randomUUID().toString();
    private final List<Long> companyIds = new ArrayList<>();
    private User admin;

    @BeforeEach
    void createAdmin() {
        when(mapShopFinder.isNear(anyString(), anyDouble(), anyDouble())).thenReturn(true);
        admin = accountService.create("admin-" + testId + "@example.com", PASSWORD, UserRole.ADMIN);
    }

    @AfterEach
    void deleteOnlyWhatThisTestCreated() {
        companyRepository.deleteAllById(companyIds);
        userRepository.deleteById(admin.getId());
    }

    @Test
    void onlyOneOfTwoCompaniesGetsAMapShopAddedAtTheSameTime() throws Exception {
        String shopId = "place:" + testId;
        CompanySession first = session(createAccount("prima"));
        CompanySession second = session(createAccount("adoua"));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<StoreDto> rival = transactionTemplate.execute(status -> {
                storeService.addStore(first, storeRequest(shopId));
                Future<StoreDto> started = executor.submit(() -> storeService.addStore(second, storeRequest(shopId)));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThatThrownBy(() -> rival.get(10, TimeUnit.SECONDS)).cause().isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getCode()).isEqualTo(ErrorCode.STORE_ALREADY_CLAIMED));
        }
        assertThat(storeService.getStores(first)).hasSize(1);
        assertThat(storeService.getStores(second)).isEmpty();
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

        assertThat(storeProductService.replaceProducts(session, store.id(), seen(store), false, file).products()).isEqualTo(1);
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
                    storeService.updateStore(session, store.id(), new SaveStoreRequestDto(
                            "Colț", "Alt loc 2", 44.5, 26.1, null, null, store.version()));
                }
                return super.read(target, offset, length);
            }
        };

        assertThatThrownBy(() -> storeProductService.replaceProducts(session, store.id(), seen(store), false, file))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.STORE_CHANGED));
        assertThat(storeProductService.getProducts(session, store.id()).products()).isEmpty();
    }

    @Test
    void aShopChosenWhileItIsLinkedToTheMapGetsTheMapId() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();

        Future<ShoppingListItemDto> choice = chooseDuring(itemId, "store:" + store.id(),
                () -> storeService.updateStore(session, store.id(), new SaveStoreRequestDto(store.name(),
                        store.address(), store.latitude(), store.longitude(), shopId, null, store.version())));

        assertThat(choice.get().targetShop().shopId()).isEqualTo(shopId);
        assertThat(shoppingListService.getItems(admin.getId()).getFirst().targetShop().shopId()).isEqualTo(shopId);
    }

    @Test
    void aShopChosenByItsOldMapIdDuringARelinkIsReadFromTheMap() throws Exception {
        String oldShopId = "place:old-" + testId;
        String newShopId = "place:new-" + testId;
        when(googlePlacesClient.findPlace("old-" + testId))
                .thenReturn(Optional.of(new Place("old-" + testId, "Harta", 44.4, 26.0)));
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(oldShopId));
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, oldShopId);

        Future<ShoppingListItemDto> choice = chooseDuring(second, oldShopId,
                () -> storeService.updateStore(session, store.id(), new SaveStoreRequestDto(store.name(),
                        store.address(), store.latitude(), store.longitude(), newShopId, null, store.version())));

        assertThat(choice.get().targetShop().name()).isEqualTo("Harta");
        assertThat(shoppingListService.getItems(admin.getId()))
                .extracting(item -> item.targetShop().shopId()).containsExactlyInAnyOrder(newShopId, oldShopId);
    }

    @Test
    void aShopChosenWhileItsStoreIsDeletedStaysAMapShop() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, shopId);
        storeService.updateStore(session, store.id(), new SaveStoreRequestDto("Alt nume",
                store.address(), store.latitude(), store.longitude(), shopId, null, currentVersion(session)));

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
    void aShopChosenWhileItsStoreIsDisabledIsReadFromTheMap() throws Exception {
        String shopId = "place:" + testId;
        when(googlePlacesClient.findPlace(testId)).thenReturn(Optional.of(new Place(testId, "Harta", 44.4, 26.0)));
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();

        Future<ShoppingListItemDto> choice = chooseDuring(itemId, shopId, () -> storeAdminService.changeStatus(
                admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", currentVersion(session)));

        assertThat(choice.get().targetShop().shopId()).isEqualTo(shopId);
        assertThat(choice.get().targetShop().name()).isEqualTo("Harta");
    }

    @Test
    void aStoreThatIsNotOnTheMapCannotBeChosenWhileItsCompanyIsDisabled() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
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
    void anotherShopCanBeChosenWhileTheOldOneIsDisabled() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto oldStore = storeService.addStore(session, storeRequest(null));
        StoreDto newStore = storeService.addStore(session, storeRequest(null));
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        shoppingListService.setTargetShop(admin.getId(), itemId, "store:" + oldStore.id());

        Future<ShoppingListItemDto> choice = chooseDuring(itemId, "store:" + newStore.id(),
                () -> storeAdminService.changeStatus(admin.getId(), oldStore.id(), StoreStatus.DISABLED, "Alt loc",
                        currentVersion(session)));

        assertThat(choice.get().targetShop().shopId()).isEqualTo("store:" + newStore.id());
        assertThat(shoppingListService.getItems(admin.getId()).getFirst().targetShop().name())
                .isEqualTo(newStore.name());
    }

    @Test
    void aStoreActivatedBetweenTheTwoAttemptsIsChosen() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(shopId));
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        when(googlePlacesClient.findPlace(testId)).thenAnswer(call -> {
            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                assertThat(resultOf(executor.submit(
                        () -> storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.ACTIVE, null,
                                currentVersion(session)))).store().status()).isEqualTo(StoreStatus.ACTIVE);
            }
            return Optional.of(new Place(testId, "Harta", 44.4, 26.0));
        });

        Future<ShoppingListItemDto> choice = duringChange(
                () -> storeAdminService.changeStatus(
                        admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", currentVersion(session)),
                () -> withOneSession(() -> shoppingListService.setTargetShop(admin.getId(), itemId, shopId)));

        assertThat(choice.get().targetShop().name()).isEqualTo("Colț");
    }

    @Test
    void storesAreAlwaysLockedInTheSameOrder() throws Exception {
        String shopId = "place:" + testId;
        CompanySession session = session(createAccount("prima"));
        StoreDto lower = storeService.addStore(session, storeRequest(shopId));
        long first = shoppingListService.addItem(admin.getId(), "lapte").id();
        long second = shoppingListService.addItem(admin.getId(), "paine").id();
        shoppingListService.setTargetShop(admin.getId(), first, shopId);
        disable(lower);
        storeService.updateStore(session, lower.id(), new SaveStoreRequestDto(lower.name(), lower.address(),
                lower.latitude(), lower.longitude(), "place:new-" + testId, null, currentVersion(session)));
        StoreDto higher = storeService.addStore(session, storeRequest(shopId));
        disable(higher);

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

    private void disable(StoreDto store) {
        storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", store.version());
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
        long itemId = shoppingListService.addItem(admin.getId(), "lapte").id();
        shoppingListService.setTargetShop(admin.getId(), itemId, "store:" + store.id());

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(status -> {
                ShoppingListItem item = itemRepository.findById(itemId).orElseThrow();
                assertThat(resultOf(executor.submit(() -> storeService.updateStore(session, store.id(),
                        new SaveStoreRequestDto(store.name(), store.address(), store.latitude(), store.longitude(),
                                shopId, null, store.version())))).shopId()).isEqualTo(shopId);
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

    private ProductsVersion seen(StoreDto store) {
        return new ProductsVersion(store.locationVersion(), store.productsUploadedAt());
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
                    storeProductService.replaceProducts(session, store.id(), seen(store), false,
                            new ByteArrayInputStream("nume\nLapte nou".getBytes(StandardCharsets.UTF_8)));
                }
                return super.read(target, offset, length);
            }
        };

        assertThatThrownBy(() -> storeProductService.replaceProducts(
                session, store.id(), seen(store), false, slowFile))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.NEWER_PRODUCTS_UPLOADED));
        assertThat(storeProductService.getProducts(session, store.id()).products())
                .extracting(StoreProductDto::name).containsExactly("Lapte nou");
    }

    @Test
    void aSlowOlderUploadOfAProgramDoesNotReplaceANewerOne() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        String key = apiKeyService.createKey(session, store.id(), true).key();
        InputStream slowFile = fileReadAfter("nume\nLapte vechi", () -> {
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
            storeProductService.replaceProducts(key, testId, file("nume\nLapte nou"));
        });

        assertRefused(ErrorCode.NEWER_PRODUCTS_UPLOADED,
                () -> storeProductService.replaceProducts(key, testId, slowFile));
        assertThat(storeProductService.getProducts(session, store.id()).products())
                .extracting(StoreProductDto::name).containsExactly("Lapte nou");
    }

    @Test
    void aProgramIsRefusedIfItsKeyOrStoreIsStoppedWhileTheFileIsRead() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        Map<ErrorCode, Runnable> changes = Map.of(
                ErrorCode.INVALID_API_KEY, () -> apiKeyService.deleteKey(session, store.id()),
                ErrorCode.STORE_DISABLED, () -> storeAdminService.changeStatus(
                        admin.getId(), store.id(), StoreStatus.DISABLED, "Alt loc", currentVersion(session)));

        for (var change : changes.entrySet()) {
            storeAdminService.changeStatus(admin.getId(), store.id(), StoreStatus.ACTIVE, null, currentVersion(session));
            String key = apiKeyService.createKey(session, store.id(), true).key();
            assertRefused(change.getKey(), () -> storeProductService.replaceProducts(
                    key, testId, fileReadAfter("nume\nLapte", change.getValue())));
        }
        assertThat(storeProductService.getProducts(session, store.id()).products()).isEmpty();
    }

    @Test
    void anUploadWaitingWhileTheKeyIsReplacedIsRefused() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        String key = apiKeyService.createKey(session, store.id(), true).key();

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> upload = transactionTemplate.execute(status -> {
                apiKeyService.createKey(session, store.id(), true);
                Future<?> started = executor.submit(
                        () -> storeProductService.replaceProducts(key, testId, file("nume\nLapte")));
                assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThatThrownBy(() -> upload.get(10, TimeUnit.SECONDS)).cause().isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_API_KEY));
        }
        assertThat(storeProductService.getProducts(session, store.id()).products()).isEmpty();
    }

    @Test
    void aSlowUploadOfAProgramDoesNotHoldADatabaseConnection() throws Exception {
        CompanySession session = session(createAccount("prima"));
        StoreDto store = storeService.addStore(session, storeRequest(null));
        String key = apiKeyService.createKey(session, store.id(), true).key();
        AtomicInteger connections = new AtomicInteger(-1);

        storeProductService.replaceProducts(key, testId, fileReadAfter("nume\nLapte",
                () -> connections.set(dataSource.getHikariPoolMXBean().getActiveConnections())));

        assertThat(connections).hasValue(0);
    }

    private void assertRefused(ErrorCode code, Runnable upload) {
        assertThatThrownBy(upload::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private InputStream file(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private InputStream fileReadAfter(String text, Runnable change) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)) {
            private boolean changed;

            @Override
            public synchronized int read(byte[] target, int offset, int length) {
                if (!changed) {
                    changed = true;
                    change.run();
                }
                return super.read(target, offset, length);
            }
        };
    }

    @Test
    void anUploadWaitingWhileTheStoreGetsAnotherManagerIsRejected() throws Exception {
        CompanySession owner = session(createAccount("prima"));
        CompanyAccount manager = companyAccountRepository.save(CompanyAccount.manager(
                companyRepository.findById(companyIds.getFirst()).orElseThrow(), "Ana", "ana-" + testId + "@example.com",
                null, Instant.now()));
        CompanySession session = new CompanySession(manager.getId(), 0);
        StoreDto store = storeService.addStore(owner, storeRequestFor(manager.getId()));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> upload = transactionTemplate.execute(status -> {
                storeService.updateStore(owner, store.id(), storeRequestFor(null));
                Future<?> started = executor.submit(() -> storeProductService.replaceProducts(
                        session, store.id(), seen(store), false,
                        new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8))));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThatThrownBy(() -> upload.get(10, TimeUnit.SECONDS)).cause().isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getCode()).isEqualTo(ErrorCode.STORE_NOT_FOUND));
        }
        assertThat(storeProductService.getProducts(owner, store.id()).products()).isEmpty();
    }

    @Test
    void aLinkAskedForWhileTheEmailIsChangedIsNotSentToTheOldAddress() throws Exception {
        when(emailSender.isConfigured()).thenReturn(true);
        setEmails(true);
        long accountId = createAccount("prima");
        String oldEmail = "prima-" + testId + "@example.com";

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> request = transactionTemplate.execute(status -> {
                companyAdminService.changeEmail(admin.getId(), companyIds.getFirst(), "noua-" + testId + "@example.com");
                Future<?> started = executor.submit(() -> companyAccountService.requestLink(oldEmail, testId));
                assertThatThrownBy(() -> started.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            request.get(10, TimeUnit.SECONDS);
        } finally {
            setEmails(false);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM company_password_links WHERE account_id = ?",
                Integer.class, accountId)).isEqualTo(1);
        verify(emailSender, after(300).never()).send(eq(oldEmail), anyString(), anyString(), anyString());
    }

    private void setEmails(boolean enabled) {
        jdbcTemplate.update("UPDATE app_settings SET setting_value = ? WHERE setting_key = 'account.emails-enabled'",
                String.valueOf(enabled));
    }

    @Test
    void aLinkUsedTwiceAtTheSameTimeWorksOnce() throws Exception {
        long accountId = createAccount("prima");
        String tokenHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(testId.getBytes(StandardCharsets.UTF_8)));
        linkRepository.save(tokenHash, accountId, Instant.now().plusSeconds(60));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> second = transactionTemplate.execute(status -> {
                companyAccountService.setPassword(testId, "prima-parola");
                Future<?> started = executor.submit(() -> companyAccountService.setPassword(testId, "a-doua-parola"));
                assertThatThrownBy(() -> started.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return started;
            });
            assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS)).cause().isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_LINK));
        }
        assertThat(session(accountId).tokenVersion()).isEqualTo(1);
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
                        session, store.id(), seen(store), false,
                        new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8))),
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
        return companyAccountRepository.findAdmin(company.id()).orElseThrow().getId();
    }

    private CompanySession session(long accountId) {
        return new CompanySession(accountId, companyAccountRepository.findState(accountId).orElseThrow().tokenVersion());
    }

    private void updateCompany(Boolean enabled, String password) {
        companyAdminService.updateCompany(admin.getId(), companyIds.getFirst(), null, enabled, password, null);
    }

    private SaveStoreRequestDto storeRequestFor(Long managerId) {
        return new SaveStoreRequestDto("Colț", "Str. Mare 1", 44.45, 26.07, null, managerId, 0);
    }

    private SaveStoreRequestDto storeRequest(String shopId) {
        return new SaveStoreRequestDto("Colț", "Str. Mare 1", 44.45, 26.07, shopId, null, 0);
    }
}
