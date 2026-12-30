package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.ProductAvailability;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

public record ShopResponseDto(
        @Schema(description = "Shop name as returned by Google Places") String storeName,
        @Schema(example = "44.4285") double latitude,
        @Schema(example = "26.1024") double longitude,
        @Schema(description = "Subset of requested products this shop is expected to carry")
        List<String> products,
        @Schema(description = "Discovery source: google_places, openstreetmap or company")
        String source,
        @Schema(description = "Evidence level: CATEGORY_MATCH or CHAIN_MATCH")
        String matchConfidence,
        @Schema(description = "Id of the shop in its source (osm:, place: or store:), can be chosen as target shop",
                example = "osm:node:123456")
        String shopId,
        @Schema(description = "Id of the requested store chain this shop belongs to, null otherwise", example = "lidl")
        String chainId,
        @Schema(description = "Requested products found in the list uploaded by the shop, the other ones "
                + "are only expected by category", example = "{\"lapte\": \"IN_STOCK\"}")
        Map<String, ProductAvailability> availability,
        @Schema(description = "Id of the company store whose product list was used, the same after the store "
                + "is linked to the map, null when no list was used", example = "store:5")
        String companyStoreId
) {
    public ShopResponseDto(String storeName, double latitude, double longitude, List<String> products) {
        this(storeName, latitude, longitude, products, "unknown", "CATEGORY_MATCH", null, null, Map.of(), null);
    }
}
