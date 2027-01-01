package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ProductImportResultDto;
import com.buybeacon.backend.dto.ProductRowErrorDto;
import com.buybeacon.backend.dto.StoreProductDto;
import com.buybeacon.backend.dto.StoreProductsDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.exception.ProductRowsException;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.ProductAvailability;
import com.buybeacon.backend.model.ProductRowProblem;
import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.model.StoreProduct;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.StoreProductRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class StoreProductService {

    private static final Logger logger = LoggerFactory.getLogger(StoreProductService.class);
    private static final Pattern STOCK = Pattern.compile("[0-9]{1,9}");

    private final StoreProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final CompanyRepository companyRepository;
    private final CompanyAccess companyAccess;
    private final StoreApiKeyService apiKeyService;
    private final CategorySearchService categorySearchService;
    private final TaxonomyCatalog catalog;
    private final AppSettingsService appSettingsService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public StoreProductService(StoreProductRepository productRepository,
                               StoreRepository storeRepository,
                               CompanyRepository companyRepository,
                               CompanyAccess companyAccess,
                               StoreApiKeyService apiKeyService,
                               CategorySearchService categorySearchService,
                               TaxonomyCatalog catalog,
                               AppSettingsService appSettingsService,
                               TransactionTemplate transactionTemplate,
                               Clock clock) {
        this.productRepository = productRepository;
        this.storeRepository = storeRepository;
        this.companyRepository = companyRepository;
        this.companyAccess = companyAccess;
        this.apiKeyService = apiKeyService;
        this.categorySearchService = categorySearchService;
        this.catalog = catalog;
        this.appSettingsService = appSettingsService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StoreProductsDto getProducts(CompanySession session, long storeId) {
        CompanyAccess.Scope scope = companyAccess.scope(session);
        ProductsVersion version = findVersion(scope, storeId);
        StockAge stockAge = StockAge.now(clock, appSettingsService)
                .within(companyRepository.findById(scope.companyId()).map(Company::getStockDays).orElse(null));
        return StoreProductsDto.from(version, productRepository.findByStoreId(storeId).stream()
                .map(product -> toDto(product, stockAge.availability(product)))
                .toList());
    }

    public String getFile(CompanySession session, long storeId) {
        findVersion(companyAccess.scope(session), storeId);
        List<StoreProduct> products = productRepository.findByStoreId(storeId);
        Map<String, String> categories = categoriesInFile(
                products.stream().filter(StoreProduct::categoryChosen).toList());
        return ProductFile.write(products.stream()
                .map(product -> toRow(product, categories.getOrDefault(product.name(), "")))
                .toList());
    }

    private Map<String, String> categoriesInFile(List<StoreProduct> products) {
        List<ProductFile.Row> named = products.stream()
                .map(product -> toRow(product, categoryName(product.categoryId())))
                .toList();
        Map<String, String> readBack = findCategories(named, findChosenCategories(named));
        Set<String> knownIds = categorySearchService.findCategoriesByIdOrName(
                products.stream().map(StoreProduct::categoryId).toList()).keySet();

        Map<String, String> categories = new HashMap<>();
        products.stream().filter(product -> knownIds.contains(product.categoryId())).forEach(product ->
                categories.put(product.name(), product.categoryId().equals(readBack.get(product.name()))
                        ? categoryName(product.categoryId())
                        : product.categoryId()));
        return categories;
    }

    private ProductFile.Row toRow(StoreProduct product, String category) {
        return new ProductFile.Row(0, product.name(), category,
                product.stock() == null ? "" : product.stock().toString(), false);
    }

    public ProductImportResultDto replaceProducts(CompanySession session, long storeId, ProductsVersion seen,
                                                  boolean removeAll, InputStream file) {
        if (seen.locationVersion() == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        Instant uploadedAt = now();
        List<ProductFile.Row> rows = ProductFile.read(file);
        checkUnchanged(findVersion(companyAccess.scope(session), storeId), seen);
        if (rows.isEmpty() && !removeAll) {
            throw new ApiException(ErrorCode.EMPTY_PRODUCT_FILE);
        }
        List<StoreProduct> products = toProducts(storeId, rows, uploadedAt);

        transactionTemplate.executeWithoutResult(status ->
                save(companyAccess.lock(session), storeId, seen, products, uploadedAt));
        return toResult(storeId, products);
    }

    public ProductImportResultDto replaceProducts(String apiKey, String clientIp, InputStream file) {
        Instant uploadedAt = now();
        long storeId = apiKeyService.findStoreId(apiKey, clientIp);
        List<ProductFile.Row> rows = ProductFile.read(file);
        if (rows.isEmpty()) {
            throw new ApiException(ErrorCode.EMPTY_PRODUCT_FILE, "The product file has no products. Nothing was changed.");
        }
        List<StoreProduct> products = toProducts(storeId, rows, uploadedAt);

        transactionTemplate.executeWithoutResult(status -> {
            Instant savedAt = apiKeyService.lockStore(apiKey).getProductsUploadedAt();
            if (savedAt != null && savedAt.isAfter(uploadedAt)) {
                throw new ApiException(ErrorCode.NEWER_PRODUCTS_UPLOADED);
            }
            save(storeId, products, uploadedAt);
        });
        return toResult(storeId, products);
    }

    public ProductImportResultDto copyProducts(CompanySession session, long storeId, ProductsVersion seen,
                                               Long fromStoreId) {
        if (seen.locationVersion() == null || fromStoreId == null || fromStoreId == storeId) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        Instant copiedAt = now();
        List<StoreProduct> products = transactionTemplate.execute(status -> {
            CompanyAccess.Scope scope = companyAccess.lock(session);
            findVersion(scope, fromStoreId);
            List<StoreProduct> copied = productRepository.findByStoreId(fromStoreId).stream()
                    .map(product -> product.withoutStock(storeId, copiedAt))
                    .toList();
            if (copied.isEmpty()) {
                throw new ApiException(ErrorCode.NO_PRODUCTS_TO_COPY);
            }
            save(scope, storeId, seen, copied, copiedAt);
            return copied;
        });
        return toResult(storeId, products);
    }

    private void save(CompanyAccess.Scope scope, long storeId, ProductsVersion seen, List<StoreProduct> products,
                      Instant uploadedAt) {
        companyAccess.requireStore(scope, storeId);
        Store store = storeRepository.findByIdAndCompanyIdForUpdate(storeId, scope.companyId())
                .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
        checkUnchanged(store.getProductsVersion(), seen);
        save(storeId, products, uploadedAt);
    }

    private void save(long storeId, List<StoreProduct> products, Instant uploadedAt) {
        productRepository.replaceAll(storeId, products);
        storeRepository.saveProductUpload(storeId, uploadedAt);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private ProductImportResultDto toResult(long storeId, List<StoreProduct> products) {
        logger.info("Store {} now has {} products", storeId, products.size());
        return new ProductImportResultDto(products.size(), products.stream()
                .filter(product -> product.categoryId() == null)
                .map(StoreProduct::name)
                .toList());
    }

    private ProductsVersion findVersion(CompanyAccess.Scope scope, long storeId) {
        companyAccess.requireStore(scope, storeId);
        return storeRepository.findProductsVersion(storeId, scope.companyId())
                .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
    }

    private void checkUnchanged(ProductsVersion current, ProductsVersion seen) {
        if (!current.locationVersion().equals(seen.locationVersion())) {
            throw new ApiException(ErrorCode.STORE_CHANGED);
        }
        if (!Objects.equals(current.uploadedAt(), seen.uploadedAt())) {
            throw new ApiException(ErrorCode.NEWER_PRODUCTS_UPLOADED);
        }
    }

    private List<StoreProduct> toProducts(long storeId, List<ProductFile.Row> rows, Instant uploadedAt) {
        Map<String, List<String>> chosenCategories = findChosenCategories(rows);
        checkRows(rows, chosenCategories);

        Map<String, String> categories = findCategories(rows, chosenCategories);
        return rows.stream()
                .map(row -> new StoreProduct(storeId, row.name(), ProductNames.normalize(row.name()),
                        categories.get(row.name()), !row.category().isEmpty(),
                        row.stock().isEmpty() ? null : Integer.valueOf(row.stock()), uploadedAt))
                .toList();
    }

    private Map<String, List<String>> findChosenCategories(List<ProductFile.Row> rows) {
        return categorySearchService.findCategoriesByIdOrName(
                rows.stream().map(ProductFile.Row::category).filter(category -> !category.isEmpty()).toList());
    }

    private Map<String, String> findCategories(List<ProductFile.Row> rows, Map<String, List<String>> chosenCategories) {
        Map<String, String> foundCategories = categorySearchService.findBestCategories(rows.stream()
                .filter(row -> row.category().isEmpty()
                        || chosenCategories.getOrDefault(row.category(), List.of()).size() > 1)
                .map(ProductFile.Row::name)
                .toList());
        Map<String, String> categories = new HashMap<>();
        rows.forEach(row -> categories.put(row.name(), row.category().isEmpty()
                ? foundCategories.get(row.name())
                : closest(chosenCategories.getOrDefault(row.category(), List.of()), foundCategories.get(row.name()))));
        return categories;
    }

    private String closest(List<String> categories, String foundCategory) {
        return categories.stream()
                .min(Comparator.comparingInt(
                        category -> foundCategory == null ? 0 : -sharedLevels(category, foundCategory)))
                .orElse(null);
    }

    private int sharedLevels(String category, String other) {
        String[] levels = category.split("-");
        String[] otherLevels = other.split("-");
        int difference = Arrays.mismatch(levels, otherLevels);
        return difference < 0 ? levels.length : difference;
    }

    private void checkRows(List<ProductFile.Row> rows, Map<String, List<String>> chosenCategories) {
        List<ProductRowErrorDto> errors = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ProductFile.Row row : rows) {
            Optional<String> name = validName(row.name());
            if (row.tooManyValues()) {
                errors.add(new ProductRowErrorDto(row.number(), ProductRowProblem.TOO_MANY_VALUES, row.name()));
            } else if (name.isEmpty()) {
                errors.add(new ProductRowErrorDto(row.number(), ProductRowProblem.INVALID_NAME, row.name()));
            } else if (!names.add(ProductNames.normalize(name.get()))) {
                errors.add(new ProductRowErrorDto(row.number(), ProductRowProblem.DUPLICATE_NAME, row.name()));
            }
            if (!row.category().isEmpty() && !chosenCategories.containsKey(row.category())) {
                errors.add(new ProductRowErrorDto(row.number(), ProductRowProblem.UNKNOWN_CATEGORY, row.category()));
            }
            if (!row.stock().isEmpty() && !STOCK.matcher(row.stock()).matches()) {
                errors.add(new ProductRowErrorDto(row.number(), ProductRowProblem.INVALID_STOCK, row.stock()));
            }
        }
        if (!errors.isEmpty()) {
            throw new ProductRowsException(errors);
        }
    }

    private Optional<String> validName(String value) {
        return TextInput.singleLine(value, ProductNames.MAX_LENGTH)
                .filter(name -> ProductNames.normalize(name).length() <= ProductNames.MAX_LENGTH)
                .filter(name -> !ProductNames.words(name).isEmpty());
    }

    private StoreProductDto toDto(StoreProduct product, ProductAvailability availability) {
        return new StoreProductDto(product.name(), product.categoryId(), categoryName(product.categoryId()),
                product.categoryChosen(), product.stock(), availability, product.updatedAt());
    }

    private String categoryName(String categoryId) {
        return catalog.find(categoryId).map(TaxonomyCatalog.Category::name).orElse(null);
    }
}
