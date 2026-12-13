package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record UpdateUserRequestDto(
        @Schema(description = "New role, unchanged if missing")
        UserRole role,
        @Schema(description = "Whether the account can log in, unchanged if missing")
        Boolean enabled) {
}
