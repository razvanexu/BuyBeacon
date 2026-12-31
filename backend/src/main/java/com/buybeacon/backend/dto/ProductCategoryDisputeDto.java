package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ProductCategoryDisputeDto(
        @Schema(example = "lapte")
        String product,
        @Schema(description = "The category for everyone who did not vote")
        CategorySuggestionDto category,
        @Schema(description = "True when an admin chose the category, false when the votes did")
        boolean fixed,
        @Schema(description = "The voted categories, most votes first")
        List<Choice> choices) {

    public record Choice(CategorySuggestionDto category, long votes) {
    }

    public record Vote(long userId, String categoryId) {
    }
}
