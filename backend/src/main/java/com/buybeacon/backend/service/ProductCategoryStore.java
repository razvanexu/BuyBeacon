package com.buybeacon.backend.service;

import java.util.Collection;
import java.util.Map;

/**
 * Persistence port for product-to-category submissions, kept deliberately agnostic of the
 * storage technology (see JpaProductCategoryStore for the current Postgres/JPA adapter).
 * Swapping storage tech means writing a new implementation of this interface — no changes
 * needed in ProductCategoryService or its callers.
 */
public interface ProductCategoryStore {

    /**
     * @return the taxonomy category id with the most submissions for each product that has any.
     */
    Map<String, String> findCategories(Collection<String> normalizedProducts);

    /**
     * Records a new submission for this product. Does not overwrite prior submissions —
     * the winning category is decided by majority vote (see findCategories).
     */
    void save(String normalizedProduct, String categoryId);
}
