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
        StoreStatus status,
        @Schema(description = "Filled in only for rejected stores")
        String rejectionReason,
        @Schema(description = "Changes with every update, sent back when the store is reviewed")
        int version,
        Instant createdAt,
        Instant updatedAt) {

    public static StoreDto from(Store store) {
        StoreDetails details = store.getDetails();
        return new StoreDto(store.getId(), details.name(), details.address(), details.latitude(), details.longitude(),
                details.shopId(), store.getStatus(), store.getRejectionReason(),
                store.getVersion(), store.getCreatedAt(), store.getUpdatedAt());
    }
}
