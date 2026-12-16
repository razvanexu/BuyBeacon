package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CategorySuggestionDto(
        @Schema(description = "Taxonomy category id, sent back as categoryId when saving", example = "fb-1-3")
        String id,
        @Schema(example = "Cafea")
        String name,
        @Schema(description = "Parent category, null for a main category", example = "Băuturi")
        String parentName) {
}
