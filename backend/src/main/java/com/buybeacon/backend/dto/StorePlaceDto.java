package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Where a store with a written address is on the map")
public record StorePlaceDto(
        @Schema(description = "Latitude", example = "45.7561")
        double latitude,
        @Schema(description = "Longitude", example = "21.2260")
        double longitude,
        @Schema(description = "True when the map has exactly one place with this street, number and locality. "
                + "Otherwise the company has to choose the place itself.")
        boolean exact,
        @Schema(description = "The only map shop with the same name around an exact place, to be sent as shopId "
                + "when the store is saved", example = "osm:node:123456", nullable = true)
        String shopId,
        @Schema(description = "True when more map shops around could be this store, so the company has to choose")
        boolean shopUnclear) {
}
