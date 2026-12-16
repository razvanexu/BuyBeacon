package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.ExactCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Service
public class ProductCategoryServiceImp implements ProductCategoryService {

    private final ProductCategoryStore productCategoryStore;
    private final TaxonomyService taxonomyService;

    public ProductCategoryServiceImp(ProductCategoryStore productCategoryStore, TaxonomyService taxonomyService) {
        this.productCategoryStore = productCategoryStore;
        this.taxonomyService = taxonomyService;
    }

    @Override
    public Optional<String> lookupCategory(String product) {
        return findTaxonomyId(product)
                .map(taxonomyService::toPlacesCategory)
                .map(PlacesCategory::getCode);
    }

    @Override
    public Optional<String> findTaxonomyId(String product) {
        if (product == null || product.isBlank()) {
            return Optional.empty();
        }
        return productCategoryStore.findCategory(ProductNames.normalize(product));
    }

    @Override
    public Optional<ExactCategory> findExactCategory(String product) {
        return findTaxonomyId(product).flatMap(taxonomyService::findExactCategory);
    }

    @Override
    public ShopTypes findShopTypes(String product) {
        return taxonomyService.resolveShopTypes(
                findTaxonomyId(product).orElse(PlacesCategory.STORE.getTaxonomyId()));
    }

    @Override
    public void saveCategory(String product, String categoryCode) {
        requireName(product);
        PlacesCategory category = PlacesCategory.fromCode(categoryCode)
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY,
                        "Unknown category code: " + categoryCode));
        productCategoryStore.save(ProductNames.normalize(product), category.getTaxonomyId());
    }

    @Override
    public void saveExactCategory(String product, String categoryId) {
        requireName(product);
        taxonomyService.findExactCategory(categoryId)
                .filter(category -> taxonomyService.resolveShopTypes(category.id()).searchable())
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY));
        productCategoryStore.save(ProductNames.normalize(product), categoryId);
    }

    private void requireName(String product) {
        if (product == null || product.isBlank()) {
            throw new ApiException(ErrorCode.PRODUCT_NAME_REQUIRED);
        }
    }

    @Override
    public List<PlacesCategory> listCategories() {
        return Arrays.asList(PlacesCategory.values());
    }
}
