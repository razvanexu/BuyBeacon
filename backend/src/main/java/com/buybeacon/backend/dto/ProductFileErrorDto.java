package com.buybeacon.backend.dto;

import com.buybeacon.backend.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ProductFileErrorDto(
        String error,
        ErrorCode code,
        @Schema(example = "400")
        String status,
        @Schema(description = "All invalid values in the file")
        int errorCount,
        @Schema(description = "The first 100 invalid values")
        List<ProductRowErrorDto> rows) {
}
