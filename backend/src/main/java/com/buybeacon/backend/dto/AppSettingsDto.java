package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "In a change request, the missing settings stay as they are")
public record AppSettingsDto(
        @Schema(description = "Products allowed without an account, 1 to 50", example = "3")
        Integer guestMaxProducts,
        @Schema(description = "Products allowed with an account, 1 to 200", example = "50")
        Integer userMaxProducts,
        @Schema(description = "Days the OpenStreetMap shops of an area are reused, 1 to 30", example = "7")
        Integer osmCacheDays,
        @Schema(description = "Whether Google Places may be called", example = "true")
        Boolean placesEnabled,
        @Schema(description = "Places is called below this number of OpenStreetMap shops within 1 km, 1 to 40",
                example = "5")
        Integer placesMinOsmShops,
        @Schema(description = "Places calls allowed per day, 1 to 1000", example = "150")
        Integer placesDailyCap,
        Boolean accountEmailsEnabled,
        @Schema(description = "Stores a company may add, 1 to 100", example = "10")
        Integer companyMaxStores,
        @Schema(description = "Hours a stock of 1 to 5 stays valid after an upload, 1 to 168", example = "24")
        Integer lowStockHours,
        @Schema(description = "Hours a stock above 5 stays valid after an upload, 1 to 720", example = "168")
        Integer highStockHours) {
}
