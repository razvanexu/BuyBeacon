package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ChangePasswordRequestDto(
        @Schema(description = "The password used until now")
        String currentPassword,
        @Schema(description = "New password, at least 8 characters and at most 72 bytes")
        String newPassword,
        String code) {
}
