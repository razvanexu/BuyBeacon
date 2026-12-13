package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProductLimitDto(
        @Schema(description = "How many products the caller can have", example = "3")
        int maxProducts) {
}
