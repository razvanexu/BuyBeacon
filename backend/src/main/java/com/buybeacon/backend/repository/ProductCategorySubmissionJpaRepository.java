package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.ProductCategorySubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductCategorySubmissionJpaRepository extends JpaRepository<ProductCategorySubmission, Long> {

    /**
     * Categories submitted for a product, ranked by number of submissions (most first).
     * The generic category comes last; on a tie, the latest submission comes first.
     * The winning category is the head of this list — see JpaProductCategoryStore.
     */
    @Query("SELECT s.categoryId FROM ProductCategorySubmission s WHERE s.normalizedProduct = :product "
            + "GROUP BY s.categoryId ORDER BY CASE WHEN s.categoryId = 'na' THEN 1 ELSE 0 END, "
            + "COUNT(s) DESC, MAX(s.submittedAt) DESC")
    List<String> findRankedCategories(@Param("product") String normalizedProduct);
}
