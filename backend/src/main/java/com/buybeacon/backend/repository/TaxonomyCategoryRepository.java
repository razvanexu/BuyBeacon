package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.TaxonomyCategory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaxonomyCategoryRepository extends JpaRepository<TaxonomyCategory, String> {
}
