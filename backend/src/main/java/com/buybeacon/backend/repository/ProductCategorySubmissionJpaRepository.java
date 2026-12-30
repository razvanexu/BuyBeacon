package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.ProductCategorySubmission;
import com.buybeacon.backend.model.SavedCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ProductCategorySubmissionJpaRepository extends JpaRepository<ProductCategorySubmission, Long> {

    /**
     * Categories submitted for each product, ranked by number of submissions (most first).
     * The generic category comes last; on a tie, the latest submission comes first.
     * The winning category of a product is its first one in this list, see JpaProductCategoryStore.
     */
    @Query("SELECT new com.buybeacon.backend.model.SavedCategory(s.normalizedProduct, s.categoryId) "
            + "FROM ProductCategorySubmission s WHERE s.normalizedProduct IN :products "
            + "GROUP BY s.normalizedProduct, s.categoryId ORDER BY CASE WHEN s.categoryId = 'na' THEN 1 ELSE 0 END, "
            + "COUNT(s) DESC, MAX(s.submittedAt) DESC")
    List<SavedCategory> findRankedCategories(@Param("products") Collection<String> normalizedProducts);
}
