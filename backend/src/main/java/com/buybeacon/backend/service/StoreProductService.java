package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ProductImportResultDto;
import com.buybeacon.backend.dto.ProductRowErrorDto;
import com.buybeacon.backend.dto.StoreProductDto;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.exception.ProductRowsException;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.ProductRowProblem;
import com.buybeacon.backend.model.StoreProduct;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class StoreProductService {

    private static final Logger logger = LoggerFactory.getLogger(StoreProductService.class);
    private static final Pattern STOCK = Pattern.compile("[0-9]{1,9}");

    private final StoreProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final CompanyAccess companyAccess;
    private final CategorySearchService categorySearchService;
    private final TaxonomyCatalog catalog;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public StoreProductService(StoreProductRepository productRepository,
                               StoreRepository storeRepository,
                               CompanyAccess companyAccess,
                               CategorySearchService categorySearchService,
                               TaxonomyCatalog catalog,
                               TransactionTemplate transactionTemplate,
                               Clock clock) {
        this.productRepository = productRepository;
        this.storeRepository = storeRepository;
        this.companyAccess = companyAccess;
        this.categorySearchService = categorySearchService;
        this.catalog = catalog;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StoreProductDto> getProducts(CompanySession session, long storeId) {
        findLocationVersion(companyAccess.companyId(session), storeId);
        return productRepository.findByStoreId(storeId).stream().map(this::toDto).toList();
    }

    public ProductImportResultDto replaceProducts(CompanySession session, long storeId, Integer locationVersion,
                                                  InputStream file) {
        if (locationVersion == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        Instant uploadedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        List<ProductFile.Row> rows = ProductFile.read(file);
        checkLocation(findLocationVersion(companyAccess.companyId(session), storeId), locationVersion);
        List<StoreProduct> products = toProducts(storeId, rows, uploadedAt);

        transactionTemplate.executeWithoutResult(status -> {
            long companyId = companyAccess.lockActiveCompany(session).getId();
            Store store = storeRepository.findByIdAndCompanyIdForUpdate(storeId, companyId)
                    .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
            checkLocation(store.getLocationVersion(), locationVersion);
            if (store.hasProductsUploadedAfter(uploadedAt)) {
                throw new ApiException(ErrorCode.NEWER_PRODUCTS_UPLOADED);
            }
            productRepository.replaceAll(storeId, products);
            storeRepository.saveProductUpload(storeId, uploadedAt);
        });
        logger.info("Store {} now has {} products", storeId, products.size());
        return new ProductImportResultDto(products.size(), products.stream()
                .filter(product -> product.categoryId() == null)
                .map(StoreProduct::name)
                .toList());
    }

    private int findLocationVersion(long companyId, long storeId) {
        return storeRepository.findLocationVersion(storeId, companyId)
                .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
    }

    private void checkLocation(int currentVersion, int seenVersion) {
        if (currentVersion != seenVersion) {
            throw new ApiException(ErrorCode.STORE_CHANGED);
        }
    }

    private List<StoreProduct> toProducts(long storeId, List<ProductFile.Row> rows, Instant uploadedAt) {
        Map<String, List<String>> chosenCategories = categorySearchService.findCategoriesByIdOrName(
                rows.stream().map(ProductFile.Row::category).filter(category -> !category.isEmpty()).toList());
        checkRows(rows, chosenCategories);

        Map<String, String> foundCategories = categorySearchService.findBestCategories(rows.stream()
                .filter(row -> row.category().isEmpty() || chosenCategories.get(row.category()).size() > 1)
                .map(ProductFile.Row::name)
                .toList());
        return rows.stream()
                .map(row -> new StoreProduct(storeId, row.name(), ProductNames.normalize(row.name()),
                        row.category().isEmpty()
                                ? foundCategories.get(row.name())
                                : closest(chosenCategories.get(row.category()), foundCategories.get(row.name())),
                        !row.category().isEmpty(),
                        row.stock().isEmpty() ? null : Integer.valueOf(row.stock()), uploadedAt))
                .toList();
    }

    private String closest(List<String> categories, String foundCategory) {
        return foundCategory == null ? categories.getFirst() : categories.stream()
                .min(Comparator.comparingInt(category -> -sharedLevels(category, foundCategory)))
                .orElseThrow();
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

    private StoreProductDto toDto(StoreProduct product) {
        return new StoreProductDto(product.name(), product.categoryId(),
                catalog.find(product.categoryId()).map(TaxonomyCatalog.Category::name).orElse(null),
                product.categoryChosen(), product.stock(), product.updatedAt());
    }
}
