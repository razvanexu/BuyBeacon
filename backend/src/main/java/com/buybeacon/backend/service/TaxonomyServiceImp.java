package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.model.ExactCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.function.Function;

@Service
public class TaxonomyServiceImp implements TaxonomyService {

    static final String GENERIC_CATEGORY = "na";

    private static final Logger logger = LoggerFactory.getLogger(TaxonomyServiceImp.class);

    private final TaxonomyCategoryRepository categoryRepository;
    private final CategoryMappingRepository mappingRepository;

    public TaxonomyServiceImp(
            TaxonomyCategoryRepository categoryRepository, CategoryMappingRepository mappingRepository) {
        this.categoryRepository = categoryRepository;
        this.mappingRepository = mappingRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public ShopTypes resolveShopTypes(String categoryId) {
        return findNearest(categoryId, mappingRepository::findById)
                .map(CategoryMapping::toShopTypes)
                .orElseGet(() -> genericShopTypes(categoryId));
    }

    @Override
    @Transactional(readOnly = true)
    public PlacesCategory toPlacesCategory(String categoryId) {
        return findNearest(categoryId, PlacesCategory::fromTaxonomyId).orElse(PlacesCategory.STORE);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExactCategory> findExactCategory(String categoryId) {
        if (GENERIC_CATEGORY.equals(categoryId)) {
            return Optional.empty();
        }
        return categoryRepository.findById(categoryId)
                .map(category -> new ExactCategory(category.getId(), category.getNameRo(), shopGroup(categoryId)));
    }

    private String shopGroup(String categoryId) {
        return findNearest(categoryId, mappingRepository::findById)
                .map(CategoryMapping::getCategoryId)
                .orElse(GENERIC_CATEGORY);
    }

    private <T> Optional<T> findNearest(String categoryId, Function<String, Optional<T>> lookup) {
        String currentId = categoryId;
        while (currentId != null) {
            Optional<T> match = lookup.apply(currentId);
            if (match.isPresent()) {
                return match;
            }
            currentId = categoryRepository.findById(currentId).map(TaxonomyCategory::getParentId).orElse(null);
        }
        return Optional.empty();
    }

    private ShopTypes genericShopTypes(String categoryId) {
        logger.warn("No shop mapping for category '{}', using the generic one", categoryId);
        return mappingRepository.findById(GENERIC_CATEGORY)
                .map(CategoryMapping::toShopTypes)
                .orElseThrow(() -> new IllegalStateException(
                        "The generic category '" + GENERIC_CATEGORY + "' has no shop mapping"));
    }
}
