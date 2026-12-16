package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SetTargetShopRequestDto(
        @Schema(description = "shopId of a shop returned by /api/shops/find", example = "osm:node:123456")
        String shopId) {
}
