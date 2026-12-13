package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.PlacesCategory;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Service
public class ProductCategoryServiceImp implements ProductCategoryService {

    private final ProductCategoryStore productCategoryStore;

    public ProductCategoryServiceImp(ProductCategoryStore productCategoryStore) {
        this.productCategoryStore = productCategoryStore;
    }

    @Override
    public Optional<String> lookupCategory(String product) {
        if (product == null || product.isBlank()) {
            return Optional.empty();
        }
        return productCategoryStore.findCategory(ProductNames.normalize(product));
    }

    @Override
    public void saveCategory(String product, String placesTypeCode) {
        if (product == null || product.isBlank()) {
            throw new ApiException(ErrorCode.PRODUCT_NAME_REQUIRED);
        }
        PlacesCategory category = PlacesCategory.fromCode(placesTypeCode)
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY,
                        "Unknown category code: " + placesTypeCode));
        productCategoryStore.save(ProductNames.normalize(product), category.getCode());
    }

    @Override
    public List<PlacesCategory> listCategories() {
        return Arrays.asList(PlacesCategory.values());
    }
}
