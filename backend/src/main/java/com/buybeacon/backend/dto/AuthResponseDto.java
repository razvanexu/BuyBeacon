package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record AuthResponseDto(
        @Schema(description = "JWT access token, sent as \"Authorization: Bearer <token>\"")
        String token,
        @Schema(description = "When the token stops being valid")
        Instant expiresAt) {
}
