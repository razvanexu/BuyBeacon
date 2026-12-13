package com.buybeacon.backend.dto;

import com.buybeacon.backend.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

public record ErrorResponseDto(
        @Schema(description = "Error description in English")
        String error,
        @Schema(description = "Stable error code, used by clients to choose their own message")
        ErrorCode code,
        @Schema(description = "HTTP status", example = "400")
        String status) {

    public static ErrorResponseDto of(ErrorCode code, String message) {
        return new ErrorResponseDto(message, code, String.valueOf(code.getHttpStatus().value()));
    }
}
