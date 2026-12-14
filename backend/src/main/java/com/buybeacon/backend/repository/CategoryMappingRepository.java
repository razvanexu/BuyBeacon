package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.CategoryMapping;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryMappingRepository extends JpaRepository<CategoryMapping, String> {
}
