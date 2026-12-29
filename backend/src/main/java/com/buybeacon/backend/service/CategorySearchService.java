package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CategorySuggestionDto;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface CategorySearchService {

    List<CategorySuggestionDto> search(String query);

    Map<String, String> findBestCategories(Collection<String> products);

    Map<String, String> findCategoriesByName(Collection<String> names);

    Map<String, List<String>> findCategoriesByIdOrName(Collection<String> idsOrNames);
}
