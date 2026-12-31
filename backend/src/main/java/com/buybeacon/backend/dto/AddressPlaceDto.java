package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Where an address is on the map")
public record AddressPlaceDto(
        @Schema(description = "Latitude", example = "45.7561")
        double latitude,
        @Schema(description = "Longitude", example = "21.2260")
        double longitude,
        @Schema(description = "True when the street number was found. Otherwise the place is only close to the "
                + "address, and the company has to choose the exact place itself.")
        boolean exact,
        @Schema(description = "City or village of an exact address", example = "Timișoara", nullable = true)
        String locality) {
}
