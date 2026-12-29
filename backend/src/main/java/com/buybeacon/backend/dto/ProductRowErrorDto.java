package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.ProductRowProblem;
import io.swagger.v3.oas.annotations.media.Schema;

public record ProductRowErrorDto(
        @Schema(description = "Row number as shown in a spreadsheet, the header is row 1", example = "7")
        long row,
        ProductRowProblem problem,
        @Schema(description = "The value that is not valid", example = "12,5")
        String value) {
}
