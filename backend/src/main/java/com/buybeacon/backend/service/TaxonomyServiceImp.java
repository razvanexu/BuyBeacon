package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.model.PlacesCategory;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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
                .map(this::toShopTypes)
                .orElseGet(() -> genericShopTypes(categoryId));
    }

    @Override
    @Transactional(readOnly = true)
    public PlacesCategory toPlacesCategory(String categoryId) {
        return findNearest(categoryId, PlacesCategory::fromTaxonomyId).orElse(PlacesCategory.STORE);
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
                .map(this::toShopTypes)
                .orElseThrow(() -> new IllegalStateException(
                        "The generic category '" + GENERIC_CATEGORY + "' has no shop mapping"));
    }

    private ShopTypes toShopTypes(CategoryMapping mapping) {
        return new ShopTypes(
                mapping.isSearchable(),
                split(mapping.getOsmTags()),
                split(mapping.getPlacesTypes()),
                split(mapping.getPlacesKeywords()));
    }

    private List<String> split(String values) {
        return values.isEmpty() ? List.of() : List.of(values.split(","));
    }
}
