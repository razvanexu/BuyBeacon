package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ProductImportResultDto(
        @Schema(description = "Products the store has now", example = "120")
        int products,
        @Schema(description = "Products without a category in the file, for which none was found either")
        List<String> withoutCategory) {
}
