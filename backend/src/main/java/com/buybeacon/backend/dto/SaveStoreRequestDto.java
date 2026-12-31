package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SaveStoreRequestDto(
        @Schema(example = "Magazinul din colț")
        String name,
        @Schema(example = "Str. Banu Manta 10, București")
        String address,
        @Schema(example = "44.4560")
        Double latitude,
        @Schema(example = "26.0730")
        Double longitude,
        @Schema(description = "The same store on OpenStreetMap, if it is there",
                example = "osm:node:123456")
        String shopId,
        @Schema(description = "Store manager who handles its products, null for nobody", example = "7")
        Long managerId,
        @Schema(description = "Version of the store the caller has seen, required for a change, ignored for a new store",
                example = "0")
        Integer version) {
}
