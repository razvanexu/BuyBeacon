package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CategoryLookupResponseDto(
        @Schema(description = "Whether this product name is already in the category dictionary")
        boolean known,
        @Schema(description = "The matched category code, null if unknown", example = "supermarket")
        String category,
        @Schema(description = "Taxonomy category id, null if unknown or generic", example = "fb-1-3")
        String categoryId,
        @Schema(example = "Cafea")
        String categoryName,
        @Schema(description = "Products with the same group are sold by the same kinds of shops", example = "fb-1-3")
        String shopGroup) {
}
