package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.ProductsVersion;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

public record StoreProductsDto(
        @Schema(description = "Sent back with every product upload")
        int locationVersion,
        @Schema(description = "Null if no products were uploaded yet, sent back with every product upload")
        Instant productsUploadedAt,
        @Schema(description = "In the order of the uploaded file")
        List<StoreProductDto> products) {

    public static StoreProductsDto from(ProductsVersion version, List<StoreProductDto> products) {
        return new StoreProductsDto(version.locationVersion(), version.uploadedAt(), products);
    }
}
