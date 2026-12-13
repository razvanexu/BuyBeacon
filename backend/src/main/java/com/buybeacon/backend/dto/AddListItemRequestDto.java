package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AddListItemRequestDto(
        @Schema(description = "Product name, at most 255 characters", example = "Pâine")
        String name) {
}
