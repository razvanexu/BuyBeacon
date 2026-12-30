package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.ProductCategorySubmission;
import com.buybeacon.backend.model.SavedCategory;
import com.buybeacon.backend.repository.ProductCategorySubmissionJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Postgres/JPA-backed adapter for ProductCategoryStore. The only place in the application
 * that knows persistence is JPA and that category resolution is a majority vote across
 * submissions — everything above this (ProductCategoryService, controllers) only sees the
 * ProductCategoryStore interface.
 */
@Service
public class JpaProductCategoryStore implements ProductCategoryStore {

    private final ProductCategorySubmissionJpaRepository repository;

    public JpaProductCategoryStore(ProductCategorySubmissionJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<String, String> findCategories(Collection<String> normalizedProducts) {
        return repository.findRankedCategories(normalizedProducts).stream().collect(Collectors.toMap(
                SavedCategory::normalizedProduct, SavedCategory::categoryId, (winner, other) -> winner));
    }

    @Override
    public void save(String normalizedProduct, String categoryId) {
        repository.save(new ProductCategorySubmission(normalizedProduct, categoryId, Instant.now()));
    }
}
