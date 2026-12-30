package com.buybeacon.backend.model;

public enum ProductAvailability {
    IN_STOCK,
    SOLD_HERE;

    public ProductAvailability or(ProductAvailability other) {
        return this == IN_STOCK ? this : other;
    }
}
