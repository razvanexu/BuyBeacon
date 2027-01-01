package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.model.StoreStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record StoreDto(
        Long id,
        String name,
        String address,
        double latitude,
        double longitude,
        @Schema(example = "osm:node:123456")
        String shopId,
        @Schema(description = "Who handles its products besides the company admin, null if nobody")
        StoreManagerDto manager,
        StoreStatus status,
        @Schema(description = "Filled in only for disabled stores")
        String disabledReason,
        @Schema(description = "Changes with every update, sent back with every change of the store")
        int version,
        @Schema(description = "Changes when the store moves, sent with every product upload")
        int locationVersion,
        @Schema(description = "The store moved after the last product upload, so its products are not shown")
        boolean productsOutdated,
        boolean hasProducts,
        @Schema(description = "Null if no products were uploaded yet")
        Instant productsUploadedAt,
        @Schema(description = "Null if programs cannot upload products for this store")
        Instant apiKeyCreatedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static StoreDto from(Store store) {
        StoreDetails details = store.getDetails();
        return new StoreDto(store.getId(), details.name(), details.address(), details.latitude(), details.longitude(),
                details.shopId(), StoreManagerDto.from(store.getManager()), store.getStatus(), store.getDisabledReason(),
                store.getVersion(), store.getLocationVersion(), store.areProductsOutdated(),
                store.hasProducts(),
                store.getProductsUploadedAt(), store.getApiKeyCreatedAt(),
                store.getCreatedAt(), store.getUpdatedAt());
    }
}
