package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CreateCompanyRequestDto(
        @Schema(example = "Magazinul din colț SRL")
        String name,
        @Schema(description = "Login email of the company admin, not case sensitive", example = "firma@example.com")
        String email,
        @Schema(description = "Initial password, at least 8 characters and at most 72 bytes. Without it, the company admin gets a link by email")
        String password) {
}
