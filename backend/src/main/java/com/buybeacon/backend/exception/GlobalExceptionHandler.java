package com.buybeacon.backend.exception;

import com.buybeacon.backend.dto.ErrorResponseDto;
import com.buybeacon.backend.dto.ProductFileErrorDto;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final int MAX_REPORTED_ROWS = 100;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponseDto> handleApiException(ApiException apiException) {
        return response(apiException.getCode(), apiException.getMessage());
    }

    @ExceptionHandler(ProductRowsException.class)
    public ResponseEntity<ProductFileErrorDto> handleInvalidProductRows(ProductRowsException ex) {
        ErrorCode code = ex.getCode();
        return ResponseEntity.status(code.getHttpStatus()).body(new ProductFileErrorDto(
                ex.getMessage(), code, String.valueOf(code.getHttpStatus().value()), ex.getRows().size(),
                ex.getRows().stream().limit(MAX_REPORTED_ROWS).toList()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponseDto> handleUnreadableRequest(HttpMessageNotReadableException ex) {
        return response(ErrorCode.MALFORMED_REQUEST, ErrorCode.MALFORMED_REQUEST.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponseDto> handleInvalidParameter(MethodArgumentTypeMismatchException ex) {
        return response(ErrorCode.MALFORMED_REQUEST, "Invalid value for " + ex.getName() + ".");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleGenericException(Exception ex) {
        return response(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResourceFound(NoResourceFoundException ex) {
        return ResponseEntity.notFound().build();
    }

    private ResponseEntity<ErrorResponseDto> response(ErrorCode code, String message) {
        return ResponseEntity.status(code.getHttpStatus()).body(ErrorResponseDto.of(code, message));
    }
}
