package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategoryMappingDto;
import com.buybeacon.backend.dto.SaveCategoryMappingRequestDto;
import com.buybeacon.backend.entity.CategoryMapping;
import com.buybeacon.backend.entity.TaxonomyCategory;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.ShopTypes;
import com.buybeacon.backend.repository.CategoryMappingRepository;
import com.buybeacon.backend.repository.TaxonomyCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CategoryMappingAdminServiceImp implements CategoryMappingAdminService {

    private static final Pattern OSM_TAG = Pattern.compile("(shop|amenity)=[a-z0-9_-]+");
    private static final Pattern PLACES_TYPE = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Pattern PLACES_KEYWORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} -]*");
    private static final int MAX_OSM_TAGS_LENGTH = 500;
    private static final int MAX_PLACES_LENGTH = 255;
    private static final Logger logger = LoggerFactory.getLogger(CategoryMappingAdminServiceImp.class);

    private final CategoryMappingRepository mappingRepository;
    private final TaxonomyCategoryRepository categoryRepository;

    public CategoryMappingAdminServiceImp(
            CategoryMappingRepository mappingRepository, TaxonomyCategoryRepository categoryRepository) {
        this.mappingRepository = mappingRepository;
        this.categoryRepository = categoryRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryMappingDto> getMappings() {
        List<CategoryMapping> mappings = mappingRepository.findAll(Sort.by("categoryId"));
        Map<String, String> names = categoryRepository
                .findAllById(mappings.stream().map(CategoryMapping::getCategoryId).toList()).stream()
                .collect(Collectors.toMap(TaxonomyCategory::getId, TaxonomyCategory::getNameRo));
        return mappings.stream()
                .map(mapping -> CategoryMappingDto.of(
                        mapping.getCategoryId(), names.get(mapping.getCategoryId()), mapping.toShopTypes()))
                .toList();
    }

    @Override
    @Transactional
    public CategoryMappingDto saveMapping(long adminId, String categoryId, SaveCategoryMappingRequestDto request) {
        TaxonomyCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNKNOWN_CATEGORY));
        ShopTypes shopTypes = new ShopTypes(
                request.searchable() == null || request.searchable(),
                clean("osmTags", request.osmTags(), OSM_TAG, MAX_OSM_TAGS_LENGTH),
                clean("placesTypes", request.placesTypes(), PLACES_TYPE, MAX_PLACES_LENGTH),
                clean("placesKeywords", request.placesKeywords(), PLACES_KEYWORD, MAX_PLACES_LENGTH));
        checkSearchable(shopTypes);

        mappingRepository.save(new CategoryMapping(categoryId, shopTypes));
        logger.info("Admin {} mapped category {} to {}", adminId, categoryId, shopTypes);
        return CategoryMappingDto.of(categoryId, category.getNameRo(), shopTypes);
    }

    @Override
    @Transactional
    public void deleteMapping(long adminId, String categoryId) {
        if (TaxonomyServiceImp.GENERIC_CATEGORY.equals(categoryId)) {
            throw new ApiException(ErrorCode.CANNOT_DELETE_GENERIC_MAPPING);
        }
        CategoryMapping mapping = mappingRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(ErrorCode.MAPPING_NOT_FOUND));
        mappingRepository.delete(mapping);
        logger.info("Admin {} deleted the mapping of category {}", adminId, categoryId);
    }

    private List<String> clean(String field, List<String> values, Pattern allowed, int maxLength) {
        if (values == null) {
            return List.of();
        }
        for (String value : values) {
            if (value == null || !allowed.matcher(value).matches()) {
                throw new ApiException(ErrorCode.INVALID_MAPPING, "Invalid value in " + field + ": " + value);
            }
        }
        List<String> distinct = values.stream().distinct().toList();
        if (String.join(",", distinct).length() > maxLength) {
            throw new ApiException(ErrorCode.INVALID_MAPPING, "Too many values in " + field + ".");
        }
        return distinct;
    }

    private void checkSearchable(ShopTypes shopTypes) {
        if (shopTypes.searchable() && shopTypes.osmTags().isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_MAPPING, "A searchable category needs at least one OSM tag.");
        }
        boolean empty = shopTypes.osmTags().isEmpty()
                && shopTypes.placesTypes().isEmpty()
                && shopTypes.placesKeywords().isEmpty();
        if (!shopTypes.searchable() && !empty) {
            throw new ApiException(ErrorCode.INVALID_MAPPING,
                    "A category that is not searchable cannot have tags, types or keywords.");
        }
    }
}
