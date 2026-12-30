package com.buybeacon.backend.model;

public enum ProductAvailability {
    IN_STOCK,
    OLD_STOCK,
    SOLD_HERE;

    public ProductAvailability or(ProductAvailability other) {
        return compareTo(other) <= 0 ? this : other;
    }
}
