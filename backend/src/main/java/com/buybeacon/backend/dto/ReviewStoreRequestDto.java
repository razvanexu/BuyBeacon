package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.StoreStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record ReviewStoreRequestDto(
        @Schema(description = "APPROVED or REJECTED")
        StoreStatus status,
        @Schema(description = "Required for a rejection, shown to the company, at most 500 characters")
        String reason,
        @Schema(description = "Version of the store the admin has seen", example = "0")
        Integer version) {
}
