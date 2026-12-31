package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A shop from OpenStreetMap that a company can link its store to")
public record MapShopDto(
        @Schema(description = "Shop ID, to be sent as shopId when the store is saved", example = "osm:node:123456")
        String shopId,
        @Schema(description = "Name on the map", example = "Mega Image")
        String name,
        @Schema(description = "Latitude", example = "44.4268")
        double latitude,
        @Schema(description = "Longitude", example = "26.1025")
        double longitude,
        @Schema(description = "Distance from the requested place, in meters", example = "12")
        int distanceMeters) {
}
