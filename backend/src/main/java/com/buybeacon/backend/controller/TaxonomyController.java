package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.CategorySuggestionDto;
import com.buybeacon.backend.model.MainCategory;
import com.buybeacon.backend.service.CategorySearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/taxonomy")
@Tag(name = "Taxonomy", description = "Exact product categories")
public class TaxonomyController {

    private final CategorySearchService categorySearchService;

    public TaxonomyController(CategorySearchService categorySearchService) {
        this.categorySearchService = categorySearchService;
    }

    @GetMapping("/search")
    @Operation(summary = "Suggest categories for a product",
            description = "At most 8, best guess first. Diacritics are optional. Empty if nothing matches.")
    public List<CategorySuggestionDto> search(
            @Parameter(description = "Product or category name, e.g. \"cafea\"") @RequestParam String q) {
        return categorySearchService.search(q);
    }

    @GetMapping("/main-categories")
    @Operation(summary = "List the main categories", description = "For products without a good suggestion.")
    public List<CategorySuggestionDto> getMainCategories() {
        return Arrays.stream(MainCategory.values())
                .map(category -> new CategorySuggestionDto(category.getTaxonomyId(), category.getLabel(), null))
                .toList();
    }
}
