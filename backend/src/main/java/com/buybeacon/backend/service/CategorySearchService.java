package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategorySuggestionDto;

import java.util.List;

public interface CategorySearchService {

    List<CategorySuggestionDto> search(String query);
}
