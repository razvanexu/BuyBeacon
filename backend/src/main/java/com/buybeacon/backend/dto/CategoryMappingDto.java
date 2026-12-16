package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.ShopTypes;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record CategoryMappingDto(
        @Schema(example = "fb-1-3")
        String categoryId,
        @Schema(example = "Cafea")
        String categoryName,
        boolean searchable,
        List<String> osmTags,
        List<String> placesTypes,
        List<String> placesKeywords) {

    public static CategoryMappingDto of(String categoryId, String categoryName, ShopTypes shopTypes) {
        return new CategoryMappingDto(categoryId, categoryName, shopTypes.searchable(),
                shopTypes.osmTags(), shopTypes.placesTypes(), shopTypes.placesKeywords());
    }
}
