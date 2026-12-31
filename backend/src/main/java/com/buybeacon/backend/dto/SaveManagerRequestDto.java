package com.buybeacon.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SaveManagerRequestDto(
        @Schema(example = "Ana Pop")
        String name,
        @Schema(description = "The login email. After a change, the manager gets a new link and the old password stops working",
                example = "ana@example.com")
        String email,
        @Schema(description = "Optional, empty to remove it", example = "0722 000 000")
        String phone,
        @Schema(description = "Whether the manager can log in, unchanged if missing, ignored for a new manager")
        Boolean enabled) {
}
