package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UpdateCompanyRequestDto(
        @Schema(description = "New name, unchanged if missing")
        String name,
        @Schema(description = "Whether the company can log in and its stores can be public, unchanged if missing")
        Boolean enabled,
        @Schema(description = "New password of the company account, unchanged if missing")
        String password) {
}
