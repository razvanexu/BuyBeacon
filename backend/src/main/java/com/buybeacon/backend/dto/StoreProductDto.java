package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.ProductAvailability;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record StoreProductDto(
        @Schema(example = "Lapte Zuzu 3,5% 1L")
        String name,
        @Schema(example = "fb-1-9")
        String categoryId,
        @Schema(example = "Lapte")
        String categoryName,
        @Schema(description = "Whether the category comes from the uploaded file, not from the product name")
        boolean categoryChosen,
        @Schema(description = "Null if the store does not report it", example = "12")
        Integer stock,
        @Schema(description = "How the app shows this product now, once the store is approved")
        ProductAvailability availability,
        Instant updatedAt) {
}
