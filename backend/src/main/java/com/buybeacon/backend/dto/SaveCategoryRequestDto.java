package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SaveCategoryRequestDto(
        @Schema(description = "Product name, must not be blank", example = "lapte")
        String product,
        @Schema(description = "Category code, one of PlacesCategory's values, ignored if categoryId is sent",
                example = "supermarket")
        String category,
        @Schema(description = "Taxonomy category id, from /api/taxonomy", example = "fb-1-3")
        String categoryId) {
}
