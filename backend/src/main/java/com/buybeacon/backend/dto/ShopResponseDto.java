package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ShopResponseDto(
        @Schema(description = "Shop name as returned by Google Places") String storeName,
        @Schema(example = "44.4285") double latitude,
        @Schema(example = "26.1024") double longitude,
        @Schema(description = "Subset of requested products this shop is expected to carry")
        List<String> products,
        @Schema(description = "Discovery source: google_places or openstreetmap")
        String source,
        @Schema(description = "Evidence level: CATEGORY_MATCH or CHAIN_MATCH")
        String matchConfidence,
        @Schema(description = "Id of the shop in its source (osm: or place:), can be chosen as target shop",
                example = "osm:node:123456")
        String shopId,
        @Schema(description = "Id of the requested store chain this shop belongs to, null otherwise", example = "lidl")
        String chainId
) {
    public ShopResponseDto(String storeName, double latitude, double longitude, List<String> products) {
        this(storeName, latitude, longitude, products, "unknown", "CATEGORY_MATCH", null, null);
    }
}
