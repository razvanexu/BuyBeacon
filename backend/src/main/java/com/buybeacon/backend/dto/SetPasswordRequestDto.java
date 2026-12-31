package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SetPasswordRequestDto(
        @Schema(description = "The part of the emailed link after #")
        String token,
        @Schema(description = "At least 8 characters and at most 72 bytes")
        String password) {
}
