package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record StoreApiKeyDto(
        @Schema(description = "Shown only now, it cannot be read again")
        String key,
        Instant createdAt) {
}
