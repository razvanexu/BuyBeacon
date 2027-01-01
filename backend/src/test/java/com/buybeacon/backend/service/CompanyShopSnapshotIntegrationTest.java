package com.buybeacon.backend.service;

import com.buybeacon.backend.client.GooglePlacesClient;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.StoreProductRepository;
import com.buybeacon.backend.repository.StoreRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@AutoConfigureMockMvc
class CompanyShopSnapshotIntegrationTest {

    private static final double OLD_LATITUDE = 44.45;
    private static final String OLD_SHOP_ID = "osm:node:123";
    private static final String NEW_SHOP_ID = "osm:node:999";

    @Autowired
    private CompanyAdminService companyAdminService;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private CompanyAccountRepository accountRepository;
    @Autowired
    private StoreService storeService;
    @Autowired
    private StoreProductService storeProductService;
    @Autowired
    private StoreRepository storeRepository;
    @Autowired
    private StoreProductRepository productRepository;
    @Autowired
    private ProductCategoryService productCategoryService;
    @Autowired
    private CategorySearchService categorySearchService;
    @Autowired
    private ProductMatcher productMatcher;
    @Autowired
    private AppSettingsService appSettingsService;
    @Autowired
    private Clock clock;
    @Autowired
    private CompanyAccess companyAccess;
    @Autowired
    private StoreApiKeyService apiKeyService;
    @Autowired
    private TaxonomyCatalog catalog;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @MockitoBean
    private WebSearchService webSearchService;
    @MockitoBean
    private GooglePlacesClient googlePlacesClient;
    @MockitoBean
    private MapShopFinder mapShopFinder;

    private CompanyDto company;
    private CompanySession session;

    @BeforeEach
    void createCompany() {
        when(mapShopFinder.isNear(anyString(), anyDouble(), anyDouble())).thenReturn(true);
        company = companyAdminService.createCompany(1, "Prima", UUID.randomUUID() + "@example.com", "parola-buna");
        CompanyAccount account = accountRepository.findAdmin(company.id()).orElseThrow();
        session = new CompanySession(account.getId(), account.getTokenVersion());
    }

    @AfterEach
    void deleteCompany() {
        companyRepository.deleteById(company.id());
    }

    @Test
    void newProductsAreNeverShownAtTheOldPlace() {
        StoreDto store = storeService.addStore(session, request(OLD_LATITUDE, null));
        upload(store, "nume;stoc\nLapte vechi;9");
        assertThat(latitudes(storeRepository)).containsExactly(OLD_LATITUDE);

        for (double newLatitude : List.of(44.455, 44.6)) {
            StoreRepository movesAfterTheFirstQuery = mock(StoreRepository.class, delegatesTo(storeRepository));
            doAnswer(call -> {
                var found = storeRepository.findStoresWithPublicProducts(call.getArgument(0), call.getArgument(1));
                StoreDto seen = storeService.getStores(session).getFirst();
                upload(storeService.updateStore(session, store.id(), request(newLatitude, seen.version())),
                        "nume;stoc\nLapte nou;9");
                return found;
            }).when(movesAfterTheFirstQuery).findStoresWithPublicProducts(anyDouble(), anyDouble());

            assertThat(latitudes(movesAfterTheFirstQuery)).doesNotContain(OLD_LATITUDE)
                    .hasSize(newLatitude == 44.6 ? 0 : 1);
        }
    }

    @Test
    void aChosenMapShopNeverShowsTheProductsOfAnotherMapShop() {
        StoreDto store = storeService.addStore(session, request(OLD_LATITUDE, OLD_SHOP_ID, null));
        upload(store, "nume;stoc\nLapte vechi;9");
        assertThat(shopIds(storeRepository, OLD_SHOP_ID)).containsExactly(OLD_SHOP_ID);

        StoreRepository movesAfterTheFirstQuery = mock(StoreRepository.class, delegatesTo(storeRepository));
        doAnswer(call -> {
            var found = storeRepository.findIdsWithPublicProducts(
                    call.getArgument(0), call.getArgument(1), call.getArgument(2));
            StoreDto seen = storeService.getStores(session).getFirst();
            String newShopId = OLD_SHOP_ID.equals(seen.shopId()) ? NEW_SHOP_ID : OLD_SHOP_ID;
            upload(storeService.updateStore(
                    session, store.id(), request(44.6, newShopId, seen.version())), "nume;stoc\nLapte nou;9");
            return found;
        }).when(movesAfterTheFirstQuery).findIdsWithPublicProducts(any(), any(), any());

        assertThat(shopIds(movesAfterTheFirstQuery, OLD_SHOP_ID)).isEmpty();
        assertThat(shopIds(movesAfterTheFirstQuery, "store:" + store.id())).containsExactly(OLD_SHOP_ID);
    }

    @Test
    void aMoveDuringTheUploadIsSeenEvenWithASessionOpenForTheWholeRequest() {
        StoreDto store = storeService.addStore(session, request(OLD_LATITUDE, null));
        CategorySearchService movesTheStore = mock(CategorySearchService.class, delegatesTo(categorySearchService));
        doAnswer(call -> {
            try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
                executor.submit(() ->
                        storeService.updateStore(session, store.id(), request(44.46, store.version()))).get();
            }
            return categorySearchService.findBestCategories(call.getArgument(0));
        }).when(movesTheStore).findBestCategories(any());
        StoreProductService service = new StoreProductService(productRepository, storeRepository,
                companyRepository, companyAccess, apiKeyService, movesTheStore, catalog, appSettingsService,
                transactionTemplate, clock);

        EntityManager entityManager = entityManagerFactory.createEntityManager();
        TransactionSynchronizationManager.bindResource(entityManagerFactory, new EntityManagerHolder(entityManager));
        try {
            assertThatThrownBy(() -> service.replaceProducts(session, store.id(),
                    new ProductsVersion(store.locationVersion(), store.productsUploadedAt()), false,
                    new ByteArrayInputStream("nume\nLapte".getBytes(StandardCharsets.UTF_8))))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.STORE_CHANGED));
        } finally {
            TransactionSynchronizationManager.unbindResource(entityManagerFactory);
            entityManager.close();
        }
        assertThat(productRepository.findByStoreId(store.id())).isEmpty();
    }

    private List<Double> latitudes(StoreRepository stores) {
        return service(stores).findShops(List.of("lapte"), Map.of(), OLD_LATITUDE, 26.07).stream()
                .map(found -> found.shop().latitude())
                .toList();
    }

    private List<String> shopIds(StoreRepository stores, String chosenShopId) {
        return service(stores).findShops(List.of("lapte"), List.of(chosenShopId), null, null).stream()
                .map(found -> found.shop().shopId())
                .toList();
    }

    private CompanyShopService service(StoreRepository stores) {
        return new CompanyShopService(stores, productRepository, productCategoryService,
                categorySearchService, productMatcher, appSettingsService, clock);
    }

    private void upload(StoreDto store, String file) {
        StoreDto current = storeService.getStores(session).getFirst();
        storeProductService.replaceProducts(session, store.id(),
                new ProductsVersion(current.locationVersion(), current.productsUploadedAt()), false,
                new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)));
    }

    private SaveStoreRequestDto request(double latitude, Integer version) {
        return request(latitude, null, version);
    }

    private SaveStoreRequestDto request(double latitude, String shopId, Integer version) {
        return new SaveStoreRequestDto("Colț", "Str. Mare 1", latitude, 26.07, shopId, null, version);
    }
}
