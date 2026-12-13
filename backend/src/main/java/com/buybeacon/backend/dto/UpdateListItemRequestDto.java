package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UpdateListItemRequestDto(
        @Schema(description = "New name, unchanged if missing", example = "Pâine")
        String name,
        @Schema(description = "Whether the product was bought, unchanged if missing")
        Boolean resolved) {
}
