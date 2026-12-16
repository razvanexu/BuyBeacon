package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record SaveCategoryMappingRequestDto(
        @Schema(description = "Whether the category is sold in shops, true if missing", example = "true")
        Boolean searchable,
        @Schema(description = "OpenStreetMap tags, at least one if the category is searchable",
                example = "[\"shop=coffee\", \"shop=supermarket\"]")
        List<String> osmTags,
        @Schema(description = "Google Places types", example = "[\"supermarket\"]")
        List<String> placesTypes,
        @Schema(description = "Google Places text searches", example = "[\"aprozar\"]")
        List<String> placesKeywords) {
}
