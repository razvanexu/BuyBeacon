package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategoryMappingDto;
import com.buybeacon.backend.dto.SaveCategoryMappingRequestDto;

import java.util.List;

public interface CategoryMappingAdminService {

    List<CategoryMappingDto> getMappings();

    CategoryMappingDto saveMapping(long adminId, String categoryId, SaveCategoryMappingRequestDto request);

    void deleteMapping(long adminId, String categoryId);
}
