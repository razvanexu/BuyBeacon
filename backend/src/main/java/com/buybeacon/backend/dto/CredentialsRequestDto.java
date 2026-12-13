package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CredentialsRequestDto(
        @Schema(description = "Account email, not case sensitive", example = "ana@example.com")
        String email,
        @Schema(description = "Password, at least 8 characters and at most 72 bytes")
        String password) {
}
