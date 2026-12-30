package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record StockRequestDto(
        @Schema(description = "Product names to look for", example = "[\"lapte\", \"paine\"]")
        List<String> products,
        @Schema(description = "Ids of the shops the user chose, checked at any distance, at most one per product",
                example = "[\"osm:node:123456\"]")
        List<String> shopIds,
        @Schema(description = "User's latitude, the stores nearby are left out without it", example = "44.4268")
        Double latitude,
        @Schema(description = "User's longitude, see latitude", example = "26.1025")
        Double longitude) {
}
