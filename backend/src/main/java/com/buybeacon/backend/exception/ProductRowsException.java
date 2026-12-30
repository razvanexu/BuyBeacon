package com.buybeacon.backend.exception;

import com.buybeacon.backend.dto.ProductRowErrorDto;

import java.util.List;

public class ProductRowsException extends ApiException {

    private final transient List<ProductRowErrorDto> rows;

    public ProductRowsException(List<ProductRowErrorDto> rows) {
        super(ErrorCode.INVALID_PRODUCT_ROWS);
        this.rows = List.copyOf(rows);
    }

    public List<ProductRowErrorDto> getRows() {
        return rows;
    }
}
